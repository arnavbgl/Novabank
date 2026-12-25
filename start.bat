@echo off
rem Start all NovaBank microservices locally (Windows). Close windows or Ctrl+C to stop.
cd /d %~dp0
if not exist data mkdir data
if not exist logs mkdir logs
for %%S in (identity customer account ledger payment loan card fixed-deposit review gateway) do (
  start "novabank-%%S" java -jar services\%%S-service\target\%%S-service-2.0.0.jar
)
echo NovaBank starting: http://localhost:8080
echo Demo logins (password DemoBank42!): customer@nova.test / employee@nova.test / admin@nova.test
pause
