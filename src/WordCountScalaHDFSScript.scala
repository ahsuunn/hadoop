val text = sc.textFile("hdfs://localhost:9000/user/malik/wordcount/input_2006/2006.csv")
val counts = text.flatMap(line => line.split(",")).map(word => (word, 1)).reduceByKey(_+_)
counts.saveAsTextFile("hdfs://localhost:9000/user/malik/wordcount/output_spark")
System.out.println("Apache Spark Wordcount Completes!!!")
