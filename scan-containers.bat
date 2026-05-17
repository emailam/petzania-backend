@echo off
echo Scanning Docker containers...

echo Building containers...
docker-compose build

echo Scanning containers...
trivy image --severity HIGH,CRITICAL registration-module:latest

echo 🎉 Container scanning complete!
pause