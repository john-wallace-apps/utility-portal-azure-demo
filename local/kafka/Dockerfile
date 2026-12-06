# NIS-62: kafka-init's image. The Kafka image's JRE cannot compile Java (no jdk.compiler), so the
# script is compiled here against the image's own libraries, then run on the Kafka image itself.
# topics.json is NOT baked in: compose mounts it, so the image never holds a second copy of the list.
FROM apache/kafka:4.3.2 AS kafka

FROM eclipse-temurin:21-jdk AS build
COPY --from=kafka /opt/kafka/libs /libs
COPY CreateTopics.java /src/
RUN javac --release 21 -cp '/libs/*' -d /out /src/CreateTopics.java

FROM kafka
COPY --from=build /out /kafka-init
ENTRYPOINT ["java", "-Xmx96m", "-XX:+UseSerialGC", "-cp", "/kafka-init:/opt/kafka/libs/*", "CreateTopics", "/kafka-init/topics.json"]
