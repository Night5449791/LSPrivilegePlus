English | [简体中文](select-stack-btf-word-table-plan_ZH.md)

# Select stack compact waiter BTF word-table alignment plan (2026-11-29)

## Current state and baseline

- Branch `main`, HEAD `d1dbb2dd8525280e87ad8703c414045e14ba56b4`. Batches 1 and 2 remain an uncommitted source diff (SHA-256 `6a3c36f43daa5606c106306242b9342b4104ceb069a9fdf04cabd099324c75ae`); all diagnostic instrumentation was removed.
- Baseline: `boot-work/baseline/lsprivilege-after-batch2` (workspace root, outside the repo), SHA-256 `40e34cfeef2b4c3890f41677c1067b7c3ac444beb04d8a79f795fd9a59219b05`. It is a shape guard, not a device-gate PASS baseline.
- `coolapk.md` §2.6 records this device's BTF waiter offsets 0/24/48/56/64/80 -> local words 0/3/6/7/8/10, with `compact_waiter=1` and `pselect_waiter_shift=1`. The sprayed payload already uses those byte offsets (`support/util.cpp` `W0+0x00/0x18/0x30/0x38/0x40/0x50`).
- The on-stack compact waiter table in `src/core/route/select_stack_route.cpp:310-322` still uses the tokay-derived words 2/3/4/5/6/7/8/9/10/11/12 that the report explicitly rejected. With `waiter_shift=1`, `task` lands on global word 9 instead of the report's 7. Run 23 with `profile-select.bin` reached `route_done status=0 clean=1/1` but W1 failed (`enforce=1`, `Write 1 failed`), recorded in `device-gates/select-route-check.md`.
- L-level; user approved on 2026-11-29.

## Goals and constraints

Goal: subtract 2 from every compact waiter word index so the on-stack table matches the report's BTF layout, keep `waiter_shift=1`, and verify on cold boots that W1 starts writing.

Non-goals: no non-compact (6.6) branch change, no sprayed payload change, no trigger/waiter-task change, no profile/wire/Kotlin change, no new route, no NFDS change, no KernelSU/auto-root app work, no `kernelsnitch/`/`LegacyProfileConverter.kt`.

Constraints: `PSELECT_ROUTE_NFDS=320` provides global words 0-14; the new table with `shift=1` uses 1-11, which fits. No new mutable global; no logging/allocation inside the PI window; zero compiler warnings and zero clang-tidy findings; fail closed when a waiter word cannot be placed; at least two complete cold runs; failures archived like passes.

## Change list

| File | Change | Reason |
|---|---|---|
| `src/core/route/select_stack_route.cpp:310-322` | Change compact `words[]` indices from `{2,3,4,5,6,7,8,9,10,11,12}` to `{0,1,2,3,4,5,6,7,8,9,10}`; preserve names, values and order | Align on-stack waiter fields with the BTF-derived layout already used by the sprayed payload |
| `src/core/route/select_stack_route.cpp:387-400` | Extend the `pselect route setup` diagnostic to print `in1/in2/in4`, `out1/out2/out4`, `ex0/ex1` for the new placement | Make the field placement verifiable in logs |
| `src/core/route/select_stack_route.cpp:232-246` | Count successfully placed waiter words; if not all 11 were placed, fail `prepare()` with a named step instead of continuing with a partial waiter | The new local word 0 is invalid for `waiter_shift<1`; avoid silent corruption |
| `docs/analysis/select-stack-btf-word-table-plan.md` + `_ZH.md` | This plan | L-level requirement |
| `docs/analysis/device-gates/select-stack-btf-layout.md` + `_ZH.md` | Gate record after the device runs | Evidence archive |

## Data-flow / control-flow differences

```mermaid
flowchart LR
  subgraph BEFORE[Before: tokay words]
    B0[tree_pc=2 -> in3] --> B1[pi_pc=5 -> out1] --> B2[task=8 -> out3] --> B3[lock=9 -> ex0] --> B4[ww_ctx=12 -> ex3]
  end
  subgraph AFTER[After: BTF words, shift=1]
    A0[tree_pc=0 -> in1] --> A1[pi_pc=3 -> in4] --> A2[task=6 -> out2] --> A3[lock=7 -> out3] --> A4[ww_ctx=10 -> ex1]
  end
  BEFORE -- "all local indices -2; values/order unchanged" --> AFTER
```

Invariants: `consumer_go` handshake, retry ladder, `prepare -> execute -> disarm -> destroy`, all PI-window statements, sprayed payload bytes, write value/target, and all other offsets are unchanged. Only fd_set word indices, the diagnostic, and the placement guard change.

## Compatibility and rollback

PRIV1 v2, both field tables, Kotlin, `RouteKind`/`kRouteCatalog`, profile schema, and device profile files are unchanged. Keep `profile-select.bin` at `waiter_shift=1`; do not retune shift. Rollback is a one-file revert of `select_stack_route.cpp`; the rebuilt binary must match the batch-2 shape baseline. 22 shipped 6.1 profiles use `waiter_shift=1` and are the intended beneficiaries, but none may be marked supported without a device gate.

## Verification matrix

| Check | Command / condition | Expected |
|---|---|---|
| Host | `make -C src native-host-tests` | 13 built tests pass; full target blocked by x86_64 AArch64 `yield` (environment limit) |
| Build | `ANDROID_NDK_HOME=<ndk> make -C src lsprivilege` | Exit 0, zero warnings |
| Lint | `make -C src lint-tidy` | 0 user-code findings |
| Shape | `python3 tools/cmp_disasm.py boot-work/baseline/lsprivilege-after-batch2 build/native/lsprivilege` | Six targets keep their reviewed batch-2 state; any new unreviewed diff stops the batch. Note the script has no select-route target, so it is only a partial guard |
| Device | Cold boot, CPU 6/7, single `select_stack`, `profile-select.bin` (`waiter_shift=1`, `compact_waiter=1`, `fallback=none`), KernelSU not loaded, >= 2 complete runs | Setup log shows BTF placement (`in1=fake_right`, `in4=pi_pc`, `out2=fake_task`, `out3=fake_lock`); `route_done status=0 clean=1/1`; narrow evidence `enforce 1->0` + `Write 1 complete`; full PASS needs `child is root!`, `exploit complete`, `KernelSU ready` |
| Archive | Device `Download/lsprivilege-debug-log/<time>/`, local `boot-work/run<N>-btf-layout.log`, pstore on panic | Gate note with commit, uname, uptime, CPU pair, run count, logs, verdict |

`KERNEL-PANIC-01`: a single panic does not prove causation; require same-build reproduction, a cold rerun, and stack evidence.

## Explicit preservation

Unchanged: batches 1/2 code, `kernelsnitch/`, `LegacyProfileConverter.kt`, PRIV1 v2 and both field tables, `RouteKind`/`kRouteCatalog`, frontend/backend, `PayloadPage`/`put32`/`put64`, session singleton and `g_direct_map_end`, the non-compact word table, NFDS=320, all other offsets, and the v1 conversion path.

## Progress

- [x] User approval (2026-11-29)
- [x] Read-only investigation and plan
- [x] Implement word-table change, diagnostic, placement guard
- [x] Host tests (13 built tests pass), NDK build (zero warnings), clang-tidy (0 findings), `cmp_disasm` (PASS with reviewed shifts)
- [x] Two cold-device runs (run24, run25) and gate archive: `device-gates/select-stack-btf-layout.md`, verdict FAIL
- [ ] Decide next step from evidence; no further blind change justified
