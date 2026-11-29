# Check: RANDOM_KMALLOC_CACHES on iQOO Z10x (2026-11-29)

## Question

`coolapk.md` §2.8/§4.1.3 concluded that `RANDOM_KMALLOC_CACHES` was the most likely root cause and proposed checking the vmlinux symbol table for `random_kmalloc_caches`.

## Evidence

- Kernel symbols reconstructed from the supplied `boot.img` with `vmlinux-to-elf --base-address 0xffffffc080000000` (`boot-work/vmlinux-correct.elf`). `readelf -sW | grep -i random_kmalloc` returns **no match**.
- Related symbols present: `kmalloc_caches` at `0xffffffc00961d608` (image offset `0x0161d608`, matching the profile's `selinux_blob_sizes`/report's `KMALLOC_CACHES_OFF`), `new_kmalloc_cache`, `create_kmalloc_cache`.
- Device `/proc/config.gz`: `CONFIG_SLUB=y`, `# CONFIG_SLAB is not set`, `CONFIG_SLAB_FREELIST_RANDOM=y`, `CONFIG_SLAB_FREELIST_HARDENED=y`; no `CONFIG_RANDOM_KMALLOC_CACHES`.

## Conclusion

**Observation**: no `random_kmalloc_caches` symbol; SLAB is disabled in favour of SLUB.
**Inference**: `RANDOM_KMALLOC_CACHES` cannot be enabled in this kernel (the option depends on SLAB). The report's primary root-cause hypothesis is rejected for this device.
**Unknown**: other vendor mitigations (`vr`, `mem_hooks`, `smpu_hook_v1`, `vivo_rms` from `coolapk.md` §3.3) were not analysed.

## Consequence

Switching to a different vulnerability on that premise is not justified by this check. The unresolved W1 write failure remains unexplained by the report's hypothesis.
