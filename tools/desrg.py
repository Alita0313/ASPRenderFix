#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
desrg.py —— 把 1.12.2 反编译源码里的 SRG 名（field_xxxxx_x / func_xxxxx_x）批量替换为 MCP 可读名。

用法:
    python desrg.py <输入路径> [输出目录] [--tsrg <tsrg文件>]

    输入路径: 包含 .java 的目录，或 .zip / .jar 源码包
    输出目录: 缺省为 <输入名>-desrg
    --tsrg:   缺省使用本机 Gradle 缓存的 srg_to_snapshot_20171003-1.12.tsrg
              （Forge 1.12.2-14.23.5.2864 + snapshot 20171003-1.12，与本项目构建一致）

示例:
    python tools/desrg.py "Advanced+Solar+Panels-4.3.0.jar.src" asp-desrg
"""
import argparse
import os
import re
import sys
import zipfile

DEFAULT_TSRG = os.path.join(
    os.path.expanduser("~"),
    ".gradle", "caches", "forge_gradle", "minecraft_user_repo",
    "de", "oceanlabs", "mcp", "mcp_config", "1.12.2-20200226.224830",
    "srg_to_snapshot_20171003-1.12.tsrg",
)

# SRG 标识符形如 field_145850_b / func_73660_a（数字段 + 小写字母/数字后缀）
SRG_ID_RE = re.compile(r"\b(?:field_|func_)[0-9]+_[a-zA-Z0-9_]+\b")

# JD-Core 反编译器注释产物：
#   行首行号/空白标记：  /*  341 */ 或 /*     */
JD_LINE_MARKER_RE = re.compile(r"^/\* *\d* *\*/ ?", re.M)
#   尾部横幅块：/* Location: ... \n * Java compiler version ... \n * JD-Core Version ... \n */
JD_BANNER_RE = re.compile(r"/\* *Location:[\s\S]*?\*/")


def clean_jd_artifacts(text):
    """清除 JD-Core 行号标记与尾部横幅，收拢多余空行。"""
    text = JD_BANNER_RE.sub("", text)
    text = JD_LINE_MARKER_RE.sub("", text)
    text = text.lstrip("\r\n")            # 文件头部的空注释行变空行，去掉
    text = re.sub(r"\n{3,}", "\n\n", text)  # 连续 3+ 空行收拢为 1 个
    return text.rstrip() + "\n"


def load_mappings(tsrg_path):
    """从 tsrg 读取 SRG -> MCP 名映射（SRG id 全局唯一，故用扁平字典）。

    tsrg 格式（缩进行为成员，非缩进行为类）:
        net/minecraft/client/renderer/GlStateManager net/minecraft/client/renderer/GlStateManager
            field_179154_f depthState
            func_179094_E ()V pushMatrix
    """
    mapping = {}
    with open(tsrg_path, encoding="utf-8") as f:
        for line in f:
            if not line[:1].isspace():
                continue  # 类行：1.12.2 snapshot 里左右类名相同，无需处理
            parts = line.split()
            if len(parts) >= 2 and (parts[0].startswith("field_") or parts[0].startswith("func_")):
                mapping[parts[0]] = parts[-1]  # 字段 2 列；方法 3 列，MCP 名在最后
    return mapping


def convert_text(text, mapping):
    def repl(m):
        return mapping.get(m.group(0), m.group(0))

    return SRG_ID_RE.sub(repl, text)


def iter_java_sources(src):
    """产出 (相对路径, 文本)。支持目录与 zip/jar。"""
    if os.path.isfile(src) and src.lower().endswith((".zip", ".jar", ".src.zip")):
        with zipfile.ZipFile(src) as z:
            for name in z.namelist():
                if name.endswith(".java"):
                    yield name, z.read(name).decode("utf-8", errors="replace")
    elif os.path.isdir(src):
        for root, _, files in os.walk(src):
            for fn in files:
                if fn.endswith(".java"):
                    path = os.path.join(root, fn)
                    with open(path, encoding="utf-8", errors="replace") as f:
                        yield os.path.relpath(path, src).replace(os.sep, "/"), f.read()
    else:
        raise SystemExit(f"输入不存在或不是目录/zip: {src}")


def main():
    ap = argparse.ArgumentParser(description="SRG -> MCP 反混淆 1.12.2 反编译源码")
    ap.add_argument("src", help="源码目录或 zip/jar")
    ap.add_argument("out", nargs="?", help="输出目录（缺省 <输入名>-desrg）")
    ap.add_argument("--tsrg", default=DEFAULT_TSRG, help="tsrg 映射文件路径")
    args = ap.parse_args()

    if not os.path.isfile(args.tsrg):
        raise SystemExit(f"找不到 tsrg: {args.tsrg}")

    out_dir = args.out or (args.src.rstrip("/\\") + "-desrg")
    mapping = load_mappings(args.tsrg)
    print(f"[desrg] 映射条目: {len(mapping)}（来源 {args.tsrg}）")

    total_files = replaced_files = total_hits = 0
    for rel, text in iter_java_sources(args.src):
        total_files += 1
        text = clean_jd_artifacts(text)
        new_text, n = SRG_ID_RE.subn(lambda m: mapping.get(m.group(0), m.group(0)), text)
        # 统计真实替换数（未被映射命中的保持原样，不计）
        hits = sum(1 for m in SRG_ID_RE.finditer(text) if m.group(0) in mapping)
        total_hits += hits
        if hits:
            replaced_files += 1
        dest = os.path.join(out_dir, *rel.split("/"))
        os.makedirs(os.path.dirname(dest) or out_dir, exist_ok=True)
        with open(dest, "w", encoding="utf-8", newline="\n") as f:
            f.write(new_text)

    print(f"[desrg] 处理 .java {total_files} 个，其中 {replaced_files} 个含替换，共替换 {total_hits} 处")
    print(f"[desrg] 输出目录: {os.path.abspath(out_dir)}")


if __name__ == "__main__":
    sys.exit(main())
