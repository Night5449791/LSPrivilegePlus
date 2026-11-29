# Shape review: batch 2 fake waiter task (2026-11-29)

## Identity

- Branch `main`, HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`.
- Working-tree diff SHA-256 (batch 1 + batch 2, uncommitted): `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`.
- Baseline: `boot-work/baseline/lsprivilege-after-batch1`, SHA-256 `3974baf374ebf81267e712a8a2e854ed16facbda9ecdb6b6c7dd8e63b9ee7165`.
- Candidate: rebuilt `build/native/lsprivilege` with batch 2 applied.

## `cmp_disasm.py` output

```
IDENTICAL owner_thread (69 instructions, strict)
DIFF waiter_thread: instruction count base=917 cur=935
IDENTICAL consumer_thread (165 instructions, strict)
DIFF run_main_route_threads: instruction count base=413 cur=414
LAYOUT-SHIFT do_kernel5_fake_lock_route: 173 instructions, 1 annotated address operands differ
LAYOUT-SHIFT do_one_write: 126 instructions, 1 annotated address operands differ
RESULT: FAIL
```

## Reviewed differences

1. **`waiter_thread`: intended diff.** Four extra instruction groups perform two `perf_find_task()` calls, the agreement/direct-map checks, and the store/clear of `race->waiter_task` before `waiter_ready`. No syscall or allocation is added after `waiter_ready`; the PI-futex calls keep their order.
2. **`run_main_route_threads`: one added instruction.** Normalizing away absolute addresses and immediates leaves exactly one new instruction, `str xzr, [x19, ...]`, which is the new atomic `waiter_task` zeroing in `PiRace::reset()`. The remaining differences are address/symbol-name annotations caused by the enlarged `PiRace` layout. No ordering change in thread start/join or status handling.
3. **`do_kernel5_fake_lock_route`, `do_one_write`: LAYOUT-SHIFT only.** Instruction counts are unchanged; only one annotated address operand moved because code size changed. No preparation/window/cleanup reordering.
4. **`owner_thread`, `consumer_thread`: strict IDENTICAL.** Batch 1's consumer change is correctly isolated by using the batch-1 binary as baseline.

## Conclusion

All differences are explained by the intended runtime discovery and its reset/zeroing; none show a changed order between attack code and resource preparation/reclamation. The strict FAIL is expected because the waiter thread must change. This review is not device validation; see the batch 2 device gate.
