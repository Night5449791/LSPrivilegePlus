英文版：[random-kmalloc-caches-check.md](random-kmalloc-caches-check.md)

# 检查：iQOO Z10x 上的 RANDOM_KMALLOC_CACHES（2026-11-29）

## 问题

`coolapk.md` §2.8/§4.1.3 认为 `RANDOM_KMALLOC_CACHES` 是最可能的根因，并建议查 vmlinux 符号表里是否有 `random_kmalloc_caches`。

## 证据

- 从提供的 `boot.img` 用 `vmlinux-to-elf --base-address 0xffffffc080000000` 重建符号表（`boot-work/vmlinux-correct.elf`）；`readelf -sW | grep -i random_kmalloc` **无匹配**。
- 相关符号存在：`kmalloc_caches` 在 `0xffffffc00961d608`（镜像偏移 `0x0161d608`，与 profile 和报告 `KMALLOC_CACHES_OFF` 一致）、`new_kmalloc_cache`、`create_kmalloc_cache`。
- 设备 `/proc/config.gz`：`CONFIG_SLUB=y`、`# CONFIG_SLAB is not set`、`CONFIG_SLAB_FREELIST_RANDOM=y`、`CONFIG_SLAB_FREELIST_HARDENED=y`；没有 `CONFIG_RANDOM_KMALLOC_CACHES`。

## 结论

**观察**：没有 `random_kmalloc_caches` 符号；SLAB 被禁用，使用 SLUB。
**推断**：该选项依赖 SLAB，因此在这台内核上不可能开启；报告的主要根因假设被排除。
**未知**：报告 §3.3 列出的厂商安全模块（`vr`、`mem_hooks`、`smpu_hook_v1`、`vivo_rms`）未分析。

## 后果

以该假设为依据换漏洞没有根据。W1 写入失败仍未得到解释。
