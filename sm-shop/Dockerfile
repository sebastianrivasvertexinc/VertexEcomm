FROM tomcat:10.1.62-jdk25-temurin@sha256:0ee1381252a2eb738113af8b4e259ea2c6f9a7f7e505ef1eee8442333294e260

RUN rm -rf /usr/local/tomcat/webapps/*
RUN mkdir -p /usr/local/tomcat/files

COPY ./target/ROOT.war /usr/local/tomcat/webapps/ROOT.war
COPY ./files/ /usr/local/tomcat/files/

ENV JAVA_OPTS="-Xmx1024m"

CMD ["catalina.sh", "run"]

EXPOSE 8080
