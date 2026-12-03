# syntax=docker/dockerfile:1

# ---- build: type-check + Vite production build ----
    FROM node:26-alpine AS build
    WORKDIR /src
    COPY package.json package-lock.json ./
    RUN npm ci
    COPY . .
    RUN npm run build
    
    # ---- serve: Nginx as non-root (listens on 8080) ----
    FROM nginxinc/nginx-unprivileged:stable-alpine
    COPY nginx/default.conf /etc/nginx/conf.d/default.conf
    COPY nginx/security-headers.conf /etc/nginx/snippets/security-headers.conf
    COPY --from=build /src/dist /usr/share/nginx/html
    EXPOSE 8080