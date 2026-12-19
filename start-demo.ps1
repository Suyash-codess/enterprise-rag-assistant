param(
    [ValidateSet("demo", "live")]
    [string]$Mode = "demo"
)

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
Write-Host "Starting Axlero Enterprise RAG Assistant in '$Mode' mode..." -ForegroundColor Cyan

if ($Mode -eq "demo") {
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend'; .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=demo'"
} else {
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\backend'; .\mvnw.cmd spring-boot:run"
}

Start-Process powershell -ArgumentList "-NoExit", "-Command", "cd '$Root\frontend'; npm run dev"
Write-Host "Backend: http://localhost:8081 (Swagger: http://localhost:8081/swagger-ui.html)" -ForegroundColor Green
Write-Host "Frontend: http://localhost:5173" -ForegroundColor Green
