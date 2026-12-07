FROM amazoncorretto:17-alpine-jdk AS linker
RUN jlink --add-modules java.base,java.logging,java.naming,java.xml,java.desktop,java.instrument,java.management,java.security.jgss,java.sql,jdk.crypto.ec,jdk.management,jdk.unsupported,jdk.zipfs,java.net.http \
    --compress=2 --strip-java-debug-attributes --no-header-files --no-man-pages --output /runtime

FROM alpine:3.22
RUN apk add --no-cache libstdc++ zlib
COPY --from=linker /runtime /srv/jre
COPY target/dispatch-tone-2.jar /srv/dispatch.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC"
USER 12001:12001
EXPOSE 8080
ENTRYPOINT ["/srv/jre/bin/java", "-jar", "/srv/dispatch.jar"]
