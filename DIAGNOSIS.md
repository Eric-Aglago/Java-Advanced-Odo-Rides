# Diagnosis: Odo Rides settlement job

Written before any code change. Everything here comes from running the original
`BatchTally.java` on the sample data.

## What the right answer should be

| What | Correct value |
|---|---|
| Total paid to drivers | 31,961,066 pesewas |
| Pool fares | 2,916,834 pesewas |
| Pool notes | 662 |

## What happened when I ran it

| Command | Wrong runs | Runs where a worker crashed | Files opened / closed |
|---|---|---|---|
| `stress 200 16` | 200 / 200 | 19 | 30,000 / 0 |
| `stress 50 2` | 50 / 50 | 4 | 7,500 / 0 |
| `stress 50 1` | 0 / 50 | 0 | 7,500 / 0 |

Two example wrong runs:

| Run | Total paid | Crashed? | What it means |
|---|---|---|---|
| 3 | 31,816,125 | No | About 145k short, and nothing looked wrong |
| 6 | 16,393,942 | Yes | Almost half the money missing |

## What this tells me

- **With 1 thread it's always right.** So the pay maths is fine. The problem is the
  threads getting in each other's way.
- **There are two kinds of wrong.** Sometimes it's slightly off with no error. Sometimes a
  worker crashes and a big chunk goes missing.
- **Files are never closed, even with 1 thread.** That's a separate problem, nothing to do
  with threads.
- **The job never says anything went wrong.** Even the run missing half the money printed
  a total as if it were fine.

| Problem | Type |
|---|---|
| Wrong totals | Intermittent, only under load |
| Worker crashes | Intermittent, only under load |
| Files never closed | Deterministic: every run |
| "Can't read new files" | Deterministic: builds up over time |

## What's actually broken

| # | Problem | What's going on | Why it only happens sometimes |
|---|---|---|---|
| 1 | **Driver totals lose money** | All threads write into one shared `HashMap`. Adding to a total is "read, add, write". If two threads read the same old number, one write overwrites the other and a trip's pay disappears. Making the field `final` doesn't help: it only stops the field pointing at a different map, not threads changing what's inside it. | Only when two threads update the same driver at the same moment. More threads, more chances. |
| 2 | **Pool fares lose money** | Same problem with `poolFares = poolFares + value`. | Same as above |
| 3 | **Workers crash** | One thread loops through the `warnings` list while another adds to it. Java throws an error (`ConcurrentModificationException`, or `NullPointerException` from a half-written slot). The worker gives up on the rest of its file, so those trips are never counted. | Only when the loop and the add happen at the same time |
| 4 | **Files never closed** | Each file is opened but never closed. Eventually the computer refuses to open more files. When I lowered the limit to 200 files, it failed within two runs, even on 1 thread. | Not random. It happens every time; it just takes a while to hit the limit. |
| 5 | **Errors are hidden** | If a file can't be read, it prints a message and skips the file. If a worker crashes, nobody is told. If it runs out of time, nobody checks. The total still gets reported as correct. | Shows up whenever 3 or 4 happen |
| 6 | **New trip types are ignored** | The code only handles `STANDARD` and `POOL`. Anything else is skipped silently. When deliveries launch, those drivers would be paid nothing. | Not seen yet, because the data has no other types |

## Which matters most

| Rank | Problem | Why |
|---|---|---|
| 1 | Driver totals lose money (#1) | It happens on almost every busy run, gives no error, and the numbers look believable. Drivers get paid wrong and nobody notices. |
| 2 | Workers crash (#3) | Big chunks of pay go missing |
| 3 | Files never closed + errors hidden (#4, #5) | Whole files quietly drop out of the totals over time |
| 4 | New trip types ignored (#6) | Will definitely hurt when deliveries launch. It's happened to Odo before. |
| 5 | Pool fares wrong (#2) | Wrong report, but doesn't change what drivers are paid |

**Most dangerous: #1.** Odo's biggest fear is paying drivers wrong. This bug does exactly
that, on the busiest days, and the totals look right. Run 3 was 145k pesewas short with
no warning at all.

## How I'll fix it

1. **Stop sharing.** Each file gets worked out on its own, and the results are added
   together at the end. No locks, and it's still fast.
2. **Use a `Set` for pool notes** instead of a list.
3. **Always close files**, using try-with-resources.
4. **Fail loudly.** If any file or worker fails, the job stops and says which file,
   instead of printing a wrong total.
5. **Make trip types a fixed list**, so adding "delivery" without handling it won't compile.
6. **Keep the output exactly the same.** Same format, same 80% / 70% split, same maths.
