# Odo Rides: Daily Driver Settlement

Every evening this job reads the day's trip logs (150 files) and works out what each driver
earned, so they can be paid. Drivers keep 80% of a standard fare and 70% of a pool fare,
in pesewas.

## More detail

- [DIAGNOSIS.md](DIAGNOSIS.md): what I saw before fixing anything
- [EVIDENCE.md](EVIDENCE.md): every stress test run, before and after

## What was wrong

The job worked most of the time, but on busy days it paid drivers the wrong amount. I ran
it 200 times on 16 threads: it was wrong **195 to 200 times** every time I tried. On 1 thread it was right every
time, so the pay maths was fine. The bugs were in how the threads shared data.

Here's what I found, most serious first:

| # | Problem | What it did to the business |
|---|---|---|
| 1 | **Threads overwrote each other's totals.** Two threads would read a driver's total at the same moment, both add to it, and one wiped out the other. | Drivers were **underpaid**, with no error and a total that looked normal. The most dangerous bug, because nobody would notice. |
| 2 | **Workers crashed** when one thread changed the pool-notes list while another was reading it | The rest of that file was never counted, and up to half the day's money could go missing |
| 3 | **Files were never closed** (0 of 30,000) | After a while the job couldn't open new trip files |
| 4 | **Errors were hidden.** Unreadable files were skipped, and crashes went unreported | A wrong total was printed as if it were correct |
| 5 | **Unknown trip types were skipped** | When deliveries launch, those trips would be paid nothing |
| 6 | **Pool fares were added up the same unsafe way as #1** | The pool report was wrong |



## What's different now

- **Correct on any number of threads:** each file is worked out on its own and the
  results are added up at the end, so threads never share anything.
- **Every file is closed**, even when something goes wrong.
- **It stops instead of guessing:** a bad file, a bad line or an unknown trip type stops
  the job with a clear message. It never prints a doubtful total.
- **Deliveries can be added safely:** forget to handle a new trip type and the code won't
  compile.
- **Extra: no trip is paid twice.** If a log file is uploaded twice, the job refuses to
  run. The old code paid 202,621 pesewas extra in that case, without a word.
- **The printed report hasn't changed:** same format, same numbers.

After the fixes: **0 wrong runs out of 3,800**, on 1 to 64 threads, with every file closed.


## Why I built it this way

**Threads don't share anything.** The easy fix would be a lock, so only one thread can
update a total at a time. That's correct, but the threads end up waiting in a queue and
the job is barely faster than using one thread. Instead, each thread works out its own
file on its own and hands back the result. When all of them are done, the results are
added up in one place. With nothing shared, threads can't overwrite each other.

**No failure goes unnoticed.** Every thread's result, or its error, comes back to the job.
If anything fails, the whole job stops and says which file and line. For payroll,
"no answer and a clear reason" beats "a wrong answer": you can fix the data and rerun, but
it's hard to take money back from a driver.

**A new trip type can't be forgotten.** Trip types are a fixed list (Standard, Pool) that
the compiler knows about. Add Delivery and forget to handle it somewhere, and the code
won't build. Last time a new trip type was added, the totals were silently wrong for a
week. That can't happen this way.

**Why duplicate protection is my extra.** Nothing in the original stopped the same trip
being paid twice. A re-uploaded file is an easy mistake, and overpaying is as bad as
underpaying: Odo either loses the money or has to take it back from drivers. Each trip has
a unique id, so the job checks for repeats before paying anything.

**Kept small on purpose.** The code is 8 small classes, each with one job, so the next
person can read it in one sitting. 

## How to run it

You need **JDK 21** and **Maven**. Run these from this folder (the one with `pom.xml`).
They work in PowerShell too.

```bash
mvn -q compile

# settle the day
java -cp target/classes com.amalitech.odorides.OdoRidesApp run

# stress test: run it 200 times on 16 threads and check every result
java -cp target/classes com.amalitech.odorides.OdoRidesApp stress
java -cp target/classes com.amalitech.odorides.OdoRidesApp stress 500 8   # runs, threads

# tests plus the 100% coverage check
mvn verify
```

`run` should end with `Total paid to drivers: 31961066`. `stress` should say `0 wrong` and
show the same number of files opened and closed.

## Good to know

- **The correct answer** is in `data/EXPECTED.txt` (total paid, pool fares, pool trips).
  The stress test checks every run against it.
- **`generate`** rebuilds the sample data. It always produces the same files, so it's safe
  to run.
- **`stress`** accepts 1–100000 runs and 1–64 threads. Anything else gets a clear error.
- **CI:** GitHub Actions runs the tests and a stress test on every push.
