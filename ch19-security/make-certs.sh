#!/bin/sh
# Creates a private CA plus one server and one client certificate for local tests. Usage: make-certs.sh <dir>
set -e
cd "$1"
openssl req -x509 -newkey rsa:2048 -nodes -days 365 -subj "/CN=Bookshelf Test CA" -keyout ca.key -out ca.crt 2>/dev/null
for name in server client; do
  openssl req -newkey rsa:2048 -nodes -subj "/CN=$name" -keyout $name.key -out $name.csr 2>/dev/null
  printf 'subjectAltName=DNS:localhost,IP:127.0.0.1\n' > $name.ext
  openssl x509 -req -in $name.csr -CA ca.crt -CAkey ca.key -CAcreateserial -days 365 -extfile $name.ext -out $name.crt 2>/dev/null
done
