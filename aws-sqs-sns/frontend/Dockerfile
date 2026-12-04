# Stage 1: type-check, test and bundle the React app.
FROM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
# Empty = same origin (nginx proxy locally, ALB /api/* rule on ECS). Bake an absolute URL only for split origins.
ARG VITE_API_BASE_URL=""
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN npm run build

# Stage 2: nginx serving the static bundle on port 80.
FROM nginx:1.27-alpine
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --chmod=755 nginx/40-api-proxy.sh /docker-entrypoint.d/40-api-proxy.sh
COPY --from=build /src/dist /usr/share/nginx/html
# Optional runtime setting, e.g. http://registration-service:8080 (see docker-compose.yml).
ENV API_UPSTREAM=""
EXPOSE 80
HEALTHCHECK --interval=15s --timeout=3s CMD wget -qO- http://127.0.0.1/healthz || exit 1
