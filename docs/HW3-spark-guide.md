# HW3 Spark wordcount: manual run guide

Everything here is for this machine, with the paths that already exist on it.
Steps are written so each one can be checked before moving to the next.

Deadline: **December 10, 2026 (Thursday) 15:00**. No late submissions.
Submit one file: `output_AhsanMalikAlFarisi_50261896.txt`.

---

## 0. What is already in place

| Component | Where |
| --- | --- |
| Hadoop 3.5.0, single node | config in `~/Projects/hadoop/conf`, `HADOOP_CONF_DIR` exported from `~/.bashrc` |
| HDFS state | `/home/malik/hadoop_tmp` on btrfs (survives reboot) |
| Input dataset | `/user/malik/wordcount/input_2006/2006.csv`, 640.9 MB |
| Spark 3.5.10 | `~/opt/spark-3.5.10-bin-hadoop3`, symlink `~/opt/spark` |
| Scala | **not needed**, Spark bundles Scala 2.12.18 |
| Java 17 for Spark | pinned per project in `mise.toml`: `java = "temurin-17.0.21.1+2"` |
| Script | `src/WordCountScalaHDFSScript.scala`, paths already changed to yours |
| CRLF converter | `/usr/bin/unix2dos` (`tofrodos` does not exist on Arch) |

## 1. Do not delete the system JDK 17

The question of replacing `/usr/lib/jvm/java-17-openjdk` with the mise one: do not.
Checked with pacman:

    $ pacman -Qi jdk17-openjdk | grep 'Required By'
    Required By     : hadoop

    $ pacman -Qi hadoop | grep 'Depends On'
    Depends On      : inetutils  java-runtime-headless=17  openssh

`jdk17-openjdk` is the only package on this system that satisfies
`java-runtime-headless=17` for Hadoop. Removing it either drags `hadoop` out with
it or leaves a broken dependency, and `conf/hadoop-env.sh` line 436 hard-codes
`JAVA_HOME=/usr/lib/jvm/java-17-openjdk`, so the daemons stop starting.

It costs 425 MB out of 206 GB free. Keep it, and use the mise JDK only for Spark.
Two copies of Java 17.0.21.1 is not a problem, since they serve different tools.

## 2. Open a shell in the project directory

    cd ~/Projects/hadoop

`mise.toml` here pins Java 17, so in this directory only, `JAVA_HOME` and PATH
point at Temurin 17. Elsewhere, mise still gives you Java 27.

Check it before anything else:

    mise exec -- java -version      # expect openjdk 17.0.21.1
    echo $HADOOP_CONF_DIR           # expect /home/malik/Projects/hadoop/conf

If `HADOOP_CONF_DIR` is empty, run `source ~/.bashrc` and check again.

## 3. Make Spark reachable

Add to `~/.bashrc`, once:

    export SPARK_HOME="$HOME/opt/spark"
    export PATH="$SPARK_HOME/bin:$PATH"

Then `source ~/.bashrc`, or export them in the current shell:

    export SPARK_HOME="$HOME/opt/spark"
    export PATH="$SPARK_HOME/bin:$PATH"

Check:

    spark-shell --version
    # Spark 3.5.10, Using Scala version 2.12.18, OpenJDK 64-Bit Server VM, 17.0.21.1

The OpenJDK number is the one that matters. If it says 27, you are outside
`~/Projects/hadoop` or `mise.toml` is not being read, and Spark will fail.

## 4. Start Hadoop and confirm the 5 daemons

HW3 step 1 requires this. They are not services, so after every reboot:

    start-dfs.sh
    start-yarn.sh
    jps

Expect exactly these, plus `Jps`:

    NameNode
    DataNode
    SecondaryNameNode
    ResourceManager
    NodeManager

Confirm the input is still in HDFS:

    hdfs dfs -ls -h /user/malik/wordcount/input_2006

If HDFS has no input, reload it:

    hdfs dfs -mkdir -p /user/malik/wordcount/input_2006
    hdfs dfs -put data/2006.csv /user/malik/wordcount/input_2006/

## 5. Check the script before running it

    cat src/WordCountScalaHDFSScript.scala

It must read:

    val text = sc.textFile("hdfs://localhost:9000/user/malik/wordcount/input_2006/2006.csv")
    val counts = text.flatMap(line => line.split(",")).map(word => (word, 1)).reduceByKey(_+_)
    counts.saveAsTextFile("hdfs://localhost:9000/user/malik/wordcount/output_spark")
    System.out.println("Apache Spark Wordcount Completes!!!")

Two things to keep as they are: it splits on `","`, because that is the
professor's script and it counts CSV fields rather than linguistic words, and it
prints `Apache Spark Wordcount Completes!!!` at the end, which is your proof in
the log that the script finished.

## 6. Remove any earlier output

Spark refuses to write into an existing directory. This is the single most common
failure, and it costs nothing to prevent:

    hdfs dfs -rm -r -f /user/malik/wordcount/output_spark
    hdfs dfs -ls /user/malik/wordcount/ | grep -E 'output_spark$' \
      || echo "confirmed: output_spark does not exist"

The `$` anchor matters. A bare `grep output_spark` also matches
`output_spark_smoke`, which is a different directory, so it looks like the
removal failed when it did not.

## 7. Run it, capturing progress (HW3 step 4)

    spark-shell --master 'local[8]' --driver-memory 4g \
      -i src/WordCountScalaHDFSScript.scala \
      2>&1 | tee output_AhsanMalikAlFarisi_50261896.txt

Then, when the `scala>` prompt returns, type:

    :quit

`-i` only loads the file; it does not exit the shell. If you close the terminal
instead, the log can be cut short and you lose the tail of the progress output.

Why those flags: the driver defaults to 1 GB, which is not enough to shuffle a
640 MB input, and `local[8]` keeps 8 of your 16 cores busy instead of all of
them competing for roughly 7 GB of free RAM.

Expect a few minutes. While it runs you will see stage progress lines like
`[Stage 3:==========>  (12 + 4) / 16]`. That output is the point of the tee.

## 8. Append the output listing (HW3 step 5)

Note the difference from HW2: this assignment wants the **listing** (`-ls`), not
the values (`-cat`).

    hdfs dfs -ls /user/malik/wordcount/output_spark >> output_AhsanMalikAlFarisi_50261896.txt

You should see `_SUCCESS` plus one or more `part-00000`, `part-00001`, ... lines
appended after your progress log.

## 9. Convert to Windows line endings (HW3 step 6)

    unix2dos output_AhsanMalikAlFarisi_50261896.txt
    file output_AhsanMalikAlFarisi_50261896.txt

`file` must report `with CRLF line terminators`. If it does not, you lose 5 points.
The assignment says `todos` from `tofrodos`; that package is Ubuntu-only and is not
in the Arch repositories, so `unix2dos` from `dos2unix` is the equivalent and is
already installed.

## 10. Verify before submitting

    wc -l ./output/hw3-spark/output_AhsanMalikAlFarisi_50261896.txt
    grep -c -i 'error\|exception' ./output/hw3-spark/output_AhsanMalikAlFarisi_50261896.txt
    grep -n 'Apache Spark Wordcount Completes' ./output/hw3-spark/output_AhsanMalikAlFarisi_50261896.txt
    tail -20 ./output/hw3-spark/output_AhsanMalikAlFarisi_50261896.txt

The file should contain, in order: Spark startup noise, the script's progress
lines, the completion message, then the `-ls` listing.

Submit the file. The filename format required is `output_NAME_SID.txt`.

---

## Troubleshooting

**`UnsupportedClassVersionError` or a Scala/JVM crash at startup**
Spark is running on Java 27. You are outside `~/Projects/hadoop`, or `mise.toml`
is missing. Check `mise exec -- java -version`.

**`org.apache.spark.SparkException: Output directory already exists`**
Step 6 was skipped. Delete the directory and rerun.

**`java.lang.OutOfMemoryError: Java heap space` on the driver**
Raise `--driver-memory` to `6g`, or read less at once by repartitioning. With
640 MB of input and 4 GB it should not happen.

**`Container killed by YARN for exceeding memory limits`**
Only appears if you switch to `--master yarn`. It is the same class of problem as
HW2's virtual memory kill, and the cluster already has
`yarn.nodemanager.vmem-check-enabled=false`.

**`scala>` prompt never returns**
The job is still running. Watch the stage progress lines; a 640 MB job is not
instant.

**`hdfs: Call From ... Connection refused`**
The daemons are not running, usually after a reboot. Go back to step 4.

**The log is full of `WARN util.NativeCodeLoader` lines**
Harmless, same as in HW2. The native libraries are simply not built for this
platform and Hadoop falls back to pure Java.

## Differences from HW2, in one place

| | HW2 | HW3 |
| --- | --- | --- |
| Engine | MapReduce on YARN | Spark on `local[8]` |
| Script | `WordCount.java`, compiled to a jar | `WordCountScalaHDFSScript.scala`, run by `spark-shell -i` |
| Split rule | word-boundary regex | `line.split(",")` |
| Appended output | `hdfs dfs -cat <out>/*` (values) | `hdfs dfs -ls <out>` (listing) |
| Exit | job returns and the process ends | `:quit` must be typed |
| Java | 17, pinned in `hadoop-env.sh` | 17, pinned in `mise.toml` |
