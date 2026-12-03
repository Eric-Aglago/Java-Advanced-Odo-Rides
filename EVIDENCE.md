# Evidence: stress test runs

## Before: original code

### First session (from `DIAGNOSIS.md`)

| Command | Wrong | Crashed | Readers opened / closed |
|---|---|---|---|
| `stress 200 16` | 200 of 200 | 19 | 30,000 / 0 |
| `stress 50 2` | 50 of 50 | 4 | 7,500 / 0 |
| `stress 50 1` | 0 of 50 | 0 | 7,500 / 0 |

### Second session ([`evidence/before.txt`](evidence/before.txt))

| Command | Wrong | Crashed | Readers opened / closed |
|---|---|---|---|
| `stress 200 16` | 196 of 200 | 30 | 30,000 / 0 |
| `stress 200 16` | 195 of 200 | 38 | 30,000 / 0 |
| `stress 200 16` | 197 of 200 | 38 | 30,000 / 0 |
| `stress 200 16` | 198 of 200 | 33 | 30,000 / 0 |
| `stress 200 16` | 199 of 200 | 31 | 30,000 / 0 |
| `stress 200 1` | 0 of 200 | 0 | 30,000 / 0 |

## After each fix (`stress 200 16`, 3 runs each)

| Fix | Wrong | Crashed | Readers opened / closed | Output |
|---|---|---|---|---|
| 1. Close every file | 196, 196, 194 | 41, 44, 47 | 30,000 / 30,000 | [`after-fix-1-close-readers.txt`](evidence/after-fix-1-close-readers.txt) |
| 2. Each thread keeps its own totals | 0, 0, 0 | 0, 0, 0 | 30,000 / 30,000 | [`after-fix-2-confine-results.txt`](evidence/after-fix-2-confine-results.txt) |
| 3. Failures stop the job | 0, 0, 0 | 0, 0, 0 | 30,000 / 30,000 | [`after-fix-3-surface-failures.txt`](evidence/after-fix-3-surface-failures.txt) |
| 4. Bad lines rejected | 0, 0, 0 | 0, 0, 0 | 30,000 / 30,000 | [`after-fix-4-reject-bad-lines.txt`](evidence/after-fix-4-reject-bad-lines.txt) |
| Refactor into classes | 0, 0, 0 | 0, 0, 0 | 30,000 / 30,000 | [`after-refactor.txt`](evidence/after-refactor.txt) |
| Duplicate trips stop the job | 0, 0, 0 | 0, 0, 0 | 30,000 / 30,000 | [`after-improvement-duplicate-trips.txt`](evidence/after-improvement-duplicate-trips.txt) |

## After: final code ([`evidence/after.txt`](evidence/after.txt))

| Command | Wrong | Crashed | Readers opened / closed | Time per run |
|---|---|---|---|---|
| `stress 200 16` | 0 of 200 | 0 | 30,000 / 30,000 | 18 ms |
| `stress 200 16` | 0 of 200 | 0 | 30,000 / 30,000 | 16 ms |
| `stress 200 16` | 0 of 200 | 0 | 30,000 / 30,000 | 16 ms |
| `stress 200 16` | 0 of 200 | 0 | 30,000 / 30,000 | 16 ms |
| `stress 200 16` | 0 of 200 | 0 | 30,000 / 30,000 | 15 ms |
| `stress 200 1` | 0 of 200 | 0 | 30,000 / 30,000 | 11 ms |
| `stress 200 2` | 0 of 200 | 0 | 30,000 / 30,000 | 11 ms |
| `stress 200 8` | 0 of 200 | 0 | 30,000 / 30,000 | 14 ms |
| `stress 200 64` | 0 of 200 | 0 | 30,000 / 30,000 | 27 ms |
| `stress 2000 16` | 0 of 2,000 | 0 | 300,000 / 300,000 | 8 ms |
