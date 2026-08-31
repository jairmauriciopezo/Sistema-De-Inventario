# Build stage
FROM node:22-alpine AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Runtime stage: Caddy both serves the SPA and reverse-proxies the API.
FROM caddy:2-alpine
COPY --from=build /build/dist/frontend/browser /srv
COPY Caddyfile /etc/caddy/Caddyfile
