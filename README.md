# Tatreez

A desktop program that measures how threads change the time needed to process large text files.
Written in Java (Swing). No external libraries.

*Tatreez is Palestinian embroidery: many threads work together to form one pattern.*

Assignment 2.1, Advanced Cloud Computing and Distributed Systems. Basmalah Tareq Qaseem (2620260861).

Repository: https://github.com/basmalah-Tarq/Tatreez  
Report: [Tatreez_Report.pdf](Tatreez_Report.pdf) (also as [Word](Tatreez_Report.docx)).

## Run

1. Install a JDK, version 17 or newer.
2. Double-click `Tatreez.bat`. The first start compiles the program.
3. Put the text files in the `data` folder, or pick another folder with **Choose folder**.
4. Press **Run all parts**, then **Export results**.

Without a window:

    java -cp out tatreez.App --cli --data data --reps 10 --threads 1,2,4,8,16,32,64 --parts ABCD

## The experiments

| Part | What runs | Why |
|------|-----------|-----|
| A | Files one after another, no threads. Counts lines, words and characters. | The baseline |
| B | One thread per file, same work | Speedup = time A / time B |
| C | Sequential and one thread per file, but the work is SHA-256 | CPU-bound work |
| D | A fixed pool of N threads; files are cut into 8 MB blocks | Find the best N |

## Fair measurement

- Same files and same machine for every experiment.
- One warm-up pass before timing, so every timed run reads from the file cache.
- Every configuration is repeated (default 10). Mean, standard deviation, min and max are saved.
- Time comes from `System.nanoTime` and includes creating and joining threads.
- Every run is checked against the reference line, word and character totals.

## Folders

    src/tatreez/core   the measuring code (no user interface)
        Model.java         data types: Task, Strategy, Block, Tally
        FileProcessor.java the work on one block: counting or SHA-256
        Runner.java        sequential, thread-per-file and thread-pool execution
        Benchmark.java     Parts A to D, repetitions, speedup, efficiency
        Dataset.java       the input files and how they are cut into blocks
        Measurement.java   statistics of repeated runs
        Exporter.java      CSV and text output
        SystemInfo.java    CPU, RAM, OS, Java version
    src/tatreez/ui     the window
        MainFrame.java     layout and actions
        Chart.java         line and bar charts
        Theme.java         colours, fonts, the tatreez motif
    data/              input files
    results/           one folder per export: summary.csv, raw_runs.csv, experiment_info.txt, charts (PNG)

## Dataset

Real logs from the Hadoop Distributed File System (HDFS_v1) in the Loghub collection.

- Source: https://doi.org/10.5281/zenodo.8196385 (file `HDFS_v1.zip`, licence CC BY 4.0)
- The original `HDFS.log` is 1.58 GB. The first part of it is cut at line borders into 10 files of about 92 MB each
  (`data/hdfs_01.log` to `data/hdfs_10.log`) with `python tools/split_dataset.py download/HDFS_v1.zip data`.
- Cite: Zhu et al., "Loghub: A Large Collection of System Log Datasets for AI-driven Log Analytics", ISSRE 2023;
  Xu et al., "Detecting Large-Scale System Problems by Mining Console Logs", SOSP 2009.
