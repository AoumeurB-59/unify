# syntax=docker/dockerfile:1
# Contexte de build : racine du dépôt.

FROM node:24-alpine AS build
WORKDIR /app

COPY web/package.json web/package-lock.json ./
RUN npm ci

COPY web/index.html web/tsconfig.json web/vite.config.ts ./
COPY web/src ./src
ARG VITE_OIDC_ISSUER=http://localhost:8180/realms/unify
ARG VITE_OIDC_CLIENT_ID=unify-web
ARG VITE_OIDC_SCOPE="openid profile email"
ARG VITE_API_BASE_URL=http://localhost:8080
ENV VITE_OIDC_ISSUER=$VITE_OIDC_ISSUER
ENV VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID
ENV VITE_OIDC_SCOPE=$VITE_OIDC_SCOPE
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL
RUN npm run build

FROM nginx:alpine AS runtime
COPY infra/web/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
