# Shape review: consumer setpriority batch 1 (2026-11-28)

## Identity

- Branch `main`, HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`.
- Working-tree diff SHA-256 (uncommitted batch 1): `01ffa595ba7f63184b2771d37330127c3cc53d00ed4976508cb0907f24e2c11a`.
- Baseline: `boot-work/baseline/lsprivilege-before-batch1`, SHA-256 `03699bd8a6b77e2e2bde9b2010a7cee98125db79a6794560e1cc139e88cfcb1c`.
- Candidate: `build/native/lsprivilege` rebuilt from the same HEAD with batch 1 applied.

## `cmp_disasm.py` output

```
IDENTICAL owner_thread (69 instructions, strict)
LAYOUT-SHIFT waiter_thread: 917 instructions, 3 annotated address operands differ
DIFF consumer_thread: instruction count base=179 cur=165
LAYOUT-SHIFT run_main_route_threads: 413 instructions, 2 annotated address operands differ
LAYOUT-SHIFT do_kernel5_fake_lock_route: 173 instructions, 1 annotated address operands differ
IDENTICAL do_one_write (126 instructions, strict)
RESULT: FAIL
```

The tool reports FAIL because `consumer_thread` is intentionally changed and four functions have address-operand shifts. Per the plan, a reviewed annotation is required; this file is that review.

## Reviewed differences

1. **`consumer_thread`: expected diff, invariant preserved.**
   - Base: stack frame `sub sp, sp, #0xf0`; trigger via `bl syscall@plt` (the `sched_setattr` wrapper). Error path prints via `printf@plt` then `exit@plt`.
   - Candidate: stack frame `sub sp, sp, #0xe0` (16 bytes less because no `local_sched_attr` is built); trigger via `bl setpriority@plt`. Error path still prints then exits, matching the old wrapper's `pr_error` behavior.
   - Call sequence in both: `sched_setaffinity`, `sched_getcpu`, `printf` (cpu log), `usleep`, `consumer_calls` fetch_add, `consumer_inflight` store 1, trigger, `consumer_success` fetch_add (success path), `consumer_inflight` store 0, nice rotation `(calls % 19) + 1`, `max_calls` break. Only the trigger syscall changed.
   - The futex fallback remains in source and in the same position after the trigger. On trigger failure the wrapper's `pr_error` macro exits the process (pre-existing behavior; the old wrapper did the same), so the fallback was already not reached on that path. This batch does not change that.
2. **`waiter_thread`, `run_main_route_threads`, `do_kernel5_fake_lock_route`: LAYOUT-SHIFT only.** Instruction counts are identical; only annotated absolute address operands moved because a new `setpriority_tid` function was added and shifted later code. No instruction order or relative preparation/cleanup order changed.
3. **`owner_thread`, `do_one_write`: IDENTICAL strict.** No change.

## Conclusion

The batch 1 diff is limited to the consumer trigger and its wrapper. The shape guard cannot report PASS by strict comparison because that trigger is the intended change; this review records why the differences are acceptable. Device behavior is still unverified and must be judged by the cold-device gate, not by this review.
