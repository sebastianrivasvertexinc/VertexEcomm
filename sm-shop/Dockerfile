FROM tomcat:11.0.27-jdk25-temurin@sha256:801c473ea864cab344fcaadf22789a620acaeecd9daa85e706e06a97ebc37b94

RUN rm -rf /usr/local/tomcat/webapps/*
RUN mkdir -p /usr/local/tomcat/files

COPY ./target/ROOT.war /usr/local/tomcat/webapps/ROOT.war
COPY ./files/ /usr/local/tomcat/files/

ENV JAVA_OPTS="-Xmx1024m"

CMD ["catalina.sh", "run"]

EXPOSE 8080
