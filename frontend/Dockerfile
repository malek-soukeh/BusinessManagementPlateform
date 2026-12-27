# ---------- Build: the production bundle (apiUrl = /api, proxied by nginx) ----------
FROM node:18-alpine AS build
WORKDIR /build

# Dependencies first: this layer stays cached as long as the lock file does not change.
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY . .
RUN npx ng build --configuration production

# ---------- Serve: nginx serves the app and forwards /api to the backend ----------
FROM nginx:1.27-alpine
# openssl makes the certificates of TLS_MODE=local (docker/40-tls.sh).
RUN apk add --no-cache openssl
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --chmod=755 docker/40-tls.sh docker/50-tls-renew.sh /docker-entrypoint.d/
COPY --from=build /build/dist/frontend /usr/share/nginx/html
EXPOSE 80 443
