#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
repo=${MAVEN_REPO_LOCAL:-"$HOME/.m2/repository"}
cp=target/classes:target/test-classes
for jar in \
    org/postgresql/postgresql/42.7.4/postgresql-42.7.4.jar \
    org/mongodb/bson/5.2.0/bson-5.2.0.jar \
    org/mongodb/bson-record-codec/5.2.0/bson-record-codec-5.2.0.jar \
    org/mongodb/mongodb-driver-core/5.2.0/mongodb-driver-core-5.2.0.jar \
    org/mongodb/mongodb-driver-sync/5.2.0/mongodb-driver-sync-5.2.0.jar
do
    cp="$cp:$repo/$jar"
done
exec java -cp "$cp" "$@"
