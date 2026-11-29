# Diagnostic: write primitive tuple (2026-11-29)

## Purpose

Capture the actual rb-erase write tuple produced by `prepare_skb_payload()` and test whether the write lands at `target` or `target-8`.

## Method and evidence

- Temporary instrumentation added one `pr_info` in `prepare_skb_payload()` after `payload_write_layout()` and, in a second step, one post-route read of `request->target`. Both were removed afterwards; the source tree is back at batch-2 state (`diff SHA-256 6a3c36f4…`, binary SHA-256 `40e34cfe…`).
- Cold device runs with batch-2 profile and clean binary:
  - run18 (`boot-work/run18-diag-write.log`): logged e.g.
    `write primitive pc=ffffff800245bd80 right=ffffff801c898100 left=0000000000000000 base=ffffff801c898000 fake_task=… fake_lock=… target=ffffff800245bd88`.
    So `pc = target - 8`, `right = base + 0x100`, `left = 0`; W1 still failed, no panic.
  - run19 (`run19-bootid8-diag.log`): profile target set to boot_id + 8 so `pc` would equal boot_id; boot_id unchanged. Off-by-8 hypothesis rejected.
  - run20 (`run20-postread-diag.log`): adding a direct read of `request->target` after consumer idle caused a kernel panic (`rt_mutex_adjust_prio_chain` Oops in pstore) and device reboot. The read itself perturbed the still-running PI chain; it did not yield a target value.
  - run21 (`run21-settle.log`): `w1_settle_us` 100ms -> 1000ms with the clean batch-2 binary; W1 still failed. No timing relief from a longer settle.
- Logs from the earlier boot_id retarget runs (run11/run13) also showed no boot_id change.

## Interpretation

- **Observation**: the computed tuple is internally consistent with the intended layout (`pc = target-8`, value pointer `base+0x100`), but no observable write occurs at either `target` or `target-8`.
- **Inference (bounded)**: the failure is not explained by a simple target off-by-8 or by the post-route settle time. The post-read panic shows the PI chain is still active after the route reports success, so route-level `success=1` does not prove the kernel write completed.
- **Unknown**: no device vmlinux/BTF was available to confirm `selinux_enforcing = 0x0245bd88`, the compact waiter geometry, or the vendor rtmutex patch behaviour. The exact failing point in the rb-erase sequence is unresolved.

## Consequence

Further blind attack-code edits are not justified by this evidence. The next concrete step is to obtain the device's kernel symbols/BTF (or a boot.img-derived vmlinux) and validate the target offset and waiter geometry before another code batch. This diagnostic does not prove that any specific code change would fix W1.
