#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Resume AI - Script de Deploy Rapido para VPS Linux (Ubuntu/Debian + Docker)
# Uso: chmod +x scripts/deploy-vps.sh && ./scripts/deploy-vps.sh
# ==============================================================================

if [ ! -f ".env" ]; then
  echo "[ERRO] Arquivo .env nao encontrado. Execute: cp .env.example .env e preencha suas credenciais."
  exit 1
fi

echo "[1/3] Construindo e subindo containers de producao (PostgreSQL 16 + Spring Boot + Angular/Nginx)..."
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build

echo "[2/3] Aguardando backend ficar saudavel..."
for i in $(seq 1 30); do
  if docker compose exec -T backend wget -qO- http://localhost:8080/actuator/health >/dev/null 2>&1; then
    echo "Backend online e saudavel!"
    break
  fi
  sleep 2
done

echo "[3/3] Status dos servicos:"
docker compose ps
echo ""
echo "Deploy concluido! Acesse via HTTP na porta configurada em PUBLIC_HTTP_PORT (padrao: 80)."
