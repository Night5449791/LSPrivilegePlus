# Check: select_stack route with waiter_shift=1 (2026-11-29)

## Question

`coolapk.md` §4.1.1 proposed tuning PSELECT_SHIFT; after its consumer fix, shift=1 was the only value that did not panic. LSPrivilege exposes the analogous control as `route.select_stack.waiter_shift`.

## Method

- Data-only profile: `boot-work/profile-select.conf` / `profile-select.bin`, same offsets and physical geometry, active route changed from `tcp_zerocopy` to `select_stack` with `waiter_shift=1`, `compact_waiter=1`, `enter_delay_us=50000`, `timeout_us=200000`, consumer 1/1, `fallback=none`.
- PRIV1 header middleware id = 2; generated with `boot-work/hocon_to_priv1_select.py`.
- Binary: clean batch 2 build (no diagnostic code). Cold boot, CPU pair 6/7, KernelSU not loaded.
- Log: `boot-work/run23-select-shift1.log`.

## Result

- Native accepted the select route and logged `pselect route setup shift=1 ... out0=ffffff800245bd88` (the W1 target) and `route_done status=0 clean=1/1 step=0 errno=0 calls=1 success=1`.
- W1 still failed: `enforce` remained `1`, `Write 1 failed`, no root or handoff.
- No panic; device stayed online. An earlier malformed profile (missing route section, shift=0) caused a reboot and is not used as evidence.
- Original `profile-consumer.bin` restored to the device.

## Interpretation

**Observation**: the report's shift=1 value is usable in LSPrivilege's select route and produces the same route-level success as tcp.
**Inference**: the remaining W1 failure is not specific to the tcp route or to `waiter_shift=1`.
**Unknown**: shift values 4-8 from the report were not swept; LSPrivilege's extractor documents a valid range of 0-3, so those values are not directly comparable to the preload implementation.

## Consequence

Together with `random-kmalloc-caches-check.md`, `bootid-retarget-diagnostic.md`, `timing-tuning-diagnostic.md`, and the batch 1/2 gates, every concrete next step proposed by `coolapk.md` has now been tested or disproven on this device. Neither LSPrivilege nor the report's hypotheses have produced a root shell. Further progress needs device kernel source/BTF or a different exploit, not another blind tweak.
