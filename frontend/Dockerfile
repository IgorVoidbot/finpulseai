# syntax=docker/dockerfile:1.7
# FinPulse AI — frontend (React + Vite) servido por Nginx sem root. Contexto: frontend/

# ---------- build ----------
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
# Só o que o build usa: mudar a config do Nginx não invalida o cache do npm run build.
COPY index.html tsconfig.json vite.config.ts ./
COPY src/ src/
# Rota relativa por padrão: o Nginx encaminha /api/ ao backend (mesma origem, sem CORS).
ARG VITE_API_BASE_URL=/api/v1
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN npm run build

# ---------- runtime ----------
# nginx-unprivileged: roda como o usuário nginx (uid 101) e escuta na 8080.
FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.conf nginx/api-proxy.conf /etc/nginx/snippets/
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8080/healthz >/dev/null || exit 1
