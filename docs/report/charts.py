"""Makes the report figures (SVG) and the statistics table from a Tatreez results folder.

Usage: python charts.py <results folder> <output folder>
"""
import csv
import json
import statistics as st
import sys
from collections import defaultdict
from pathlib import Path

import matplotlib
matplotlib.use("svg")
import matplotlib.pyplot as plt

RED, OLIVE, GOLD, INK, MUTED, LINE = "#A61E2B", "#6B7A3A", "#C89B3C", "#2A2526", "#7A706B", "#E4DACB"
plt.rcParams.update({
    "font.family": "serif", "font.serif": ["Times New Roman", "DejaVu Serif"], "font.size": 10,
    "axes.edgecolor": INK, "axes.linewidth": 0.8, "axes.grid": True, "grid.color": LINE, "grid.linewidth": 0.6,
    "axes.axisbelow": True, "legend.frameon": False, "svg.fonttype": "none",
    "axes.spines.top": False, "axes.spines.right": False,
})

src, out = Path(sys.argv[1]), Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)

runs = defaultdict(list)
for r in csv.DictReader(open(src / "raw_runs.csv")):
    runs[(r["part"], r["task"], r["strategy"], int(r["threads"]))].append(float(r["seconds"]))


def stats(v):
    m = st.mean(v); s = st.stdev(v)
    return {"mean": m, "std": s, "min": min(v), "max": max(v), "median": st.median(v), "cv": 100 * s / m,
            "ci95": 2.262 * s / len(v) ** 0.5, "runs": v}


S = {k: stats(v) for k, v in runs.items()}
seqC = S[("A", "COUNT", "SEQUENTIAL", 1)]["mean"]
seqH = S[("C", "SHA256", "SEQUENTIAL", 1)]["mean"]
N = [1, 2, 3, 4, 6, 8, 12, 16, 32, 64]
D = {t: [S[("D", t, "POOL", n)] for n in N] for t in ("COUNT", "SHA256")}
base = {"COUNT": seqC, "SHA256": seqH}


def save(fig, name):
    fig.tight_layout()
    fig.savefig(out / name, format="svg")
    fig.savefig(out / name.replace(".svg", ".png"), format="png", dpi=220)
    plt.close(fig)


# Fig 1: Parts A, B, C - sequential vs one thread per file
fig, ax = plt.subplots(figsize=(6.2, 2.9))
groups = [("Counting (I/O)", "A", "COUNT", "B"), ("SHA-256 (CPU)", "C", "SHA256", "C")]
w = 0.34
for i, (label, ps, task, pp) in enumerate(groups):
    for j, (key, col, name) in enumerate([((ps, task, "SEQUENTIAL", 1), MUTED, "Sequential (1 thread)"),
                                          ((pp, task, "THREAD_PER_FILE", 10), RED, "One thread per file (10)")]):
        s = S[key]; x = i + (j - 0.5) * w
        ax.bar(x, s["mean"], w * 0.92, color=col, label=name if i == 0 else None)
        ax.errorbar(x, s["mean"], yerr=[[s["mean"] - s["min"]], [s["max"] - s["mean"]]], color=INK, capsize=3, lw=0.9)
        ax.text(x, s["max"] + 0.08, f'{s["mean"]:.2f} s', ha="center", fontsize=9)
    sp = S[(ps, task, "SEQUENTIAL", 1)]["mean"] / S[(pp, task, "THREAD_PER_FILE", 10)]["mean"]
    ax.text(i, -0.62, f"speedup {sp:.2f}x", ha="center", fontsize=9.5, color=RED, fontweight="bold")
ax.set_xticks([0, 1], [g[0] for g in groups])
ax.set_ylabel("Execution time (s)")
ax.set_ylim(0, 4.5)
ax.legend(loc="upper left", fontsize=9)
save(fig, "fig1_parts_abc.svg")

# Fig 2: Part D execution time vs threads
fig, ax = plt.subplots(figsize=(6.2, 3.0))
for t, col, mk, name in [("SHA256", RED, "o", "SHA-256 (CPU-bound)"), ("COUNT", OLIVE, "s", "Counting (I/O-bound)")]:
    ax.errorbar(range(len(N)), [s["mean"] for s in D[t]], yerr=[s["std"] for s in D[t]], color=col, marker=mk,
                ms=4.5, lw=1.4, capsize=2.5, label=name)
ax.axvline(N.index(8), color=GOLD, ls="--", lw=1)
ax.text(N.index(8) + 0.1, 3.2, "8 logical\nprocessors", color="#8a6a20", fontsize=8.5)
ax.set_xticks(range(len(N)), N)
ax.set_xlabel("Number of worker threads (fixed pool)")
ax.set_ylabel("Execution time (s)")
ax.legend(fontsize=9)
save(fig, "fig2_d_time.svg")

# Fig 3: Part D speedup vs threads, with the ideal line
fig, ax = plt.subplots(figsize=(6.2, 3.0))
ax.plot(range(6), [1, 2, 3, 4, 6, 8], color=MUTED, ls=":", lw=1.2, label="Ideal (linear) speedup")
for t, col, mk, name in [("SHA256", RED, "o", "SHA-256 (CPU-bound)"), ("COUNT", OLIVE, "s", "Counting (I/O-bound)")]:
    ax.plot(range(len(N)), [base[t] / s["mean"] for s in D[t]], color=col, marker=mk, ms=4.5, lw=1.4, label=name)
ax.axvline(N.index(8), color=GOLD, ls="--", lw=1)
ax.axhline(4, color=LINE, lw=0)
ax.set_xticks(range(len(N)), N)
ax.set_ylim(0, 4.6)
ax.set_xlabel("Number of worker threads (fixed pool)")
ax.set_ylabel("Speedup over sequential")
ax.legend(fontsize=9, loc="upper left")
save(fig, "fig3_d_speedup.svg")

# Fig 4: Part D efficiency
fig, ax = plt.subplots(figsize=(6.2, 2.6))
for t, col, mk, name in [("SHA256", RED, "o", "SHA-256"), ("COUNT", OLIVE, "s", "Counting")]:
    ax.plot(range(len(N)), [100 * base[t] / s["mean"] / n for s, n in zip(D[t], N)], color=col, marker=mk, ms=4.5,
            lw=1.4, label=name)
ax.set_xticks(range(len(N)), N)
ax.set_xlabel("Number of worker threads (fixed pool)")
ax.set_ylabel("Efficiency (%)")
ax.legend(fontsize=9)
save(fig, "fig4_d_efficiency.svg")

# Fig 5: run-to-run variation - every one of the 10 runs
fig, axes = plt.subplots(1, 2, figsize=(6.6, 3.1), gridspec_kw={"width_ratios": [1, 2.4]})
ax = axes[0]
keys = [(("A", "COUNT", "SEQUENTIAL", 1), "A\nseq"), (("B", "COUNT", "THREAD_PER_FILE", 10), "B\nper file"),
        (("C", "SHA256", "SEQUENTIAL", 1), "C\nseq"), (("C", "SHA256", "THREAD_PER_FILE", 10), "C\nper file")]
for i, (k, _) in enumerate(keys):
    v = S[k]["runs"]
    xs = [i + (j - 4.5) * 0.045 for j in range(len(v))]
    ax.scatter(xs, v, s=11, color=RED if "PER" in k[2] else MUTED, zorder=3)
    ax.hlines(S[k]["mean"], i - 0.32, i + 0.32, color=INK, lw=1.2)
ax.set_xticks(range(len(keys)), [k[1] for k in keys], fontsize=8.5)
ax.set_ylabel("Execution time of each run (s)")
ax.set_title("Parts A, B, C", fontsize=10)
ax = axes[1]
for t, col in [("SHA256", RED), ("COUNT", OLIVE)]:
    for i, s in enumerate(D[t]):
        v = s["runs"]
        xs = [i + (j - 4.5) * 0.03 for j in range(len(v))]
        ax.scatter(xs, v, s=8, color=col, zorder=3, label=None)
        ax.hlines(s["mean"], i - 0.22, i + 0.22, color=INK, lw=1)
ax.scatter([], [], s=12, color=RED, label="SHA-256")
ax.scatter([], [], s=12, color=OLIVE, label="Counting")
ax.set_xticks(range(len(N)), N, fontsize=8.5)
ax.set_xlabel("Threads (Part D)")
ax.set_title("Part D", fontsize=10)
ax.legend(fontsize=8.5)
save(fig, "fig5_variation.svg")

# Statistics for the report text
rows = []
for k, s in S.items():
    b = base[k[1]]
    n = k[3]
    rows.append({"part": k[0], "task": k[1], "strategy": k[2], "threads": n, **{x: s[x] for x in s if x != "runs"},
                 "runs": s["runs"], "speedup": b / s["mean"], "efficiency": 100 * b / s["mean"] / n})
json.dump(rows, open(out / "stats.json", "w"), indent=1)
print("written", out)
