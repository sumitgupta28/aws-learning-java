# Stage 1: type-check and bundle the React app.
FROM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Stage 2: nginx serving the static bundle on port 80 and proxying /api/ to order-service.
FROM nginx:alpine
# The official image renders /etc/nginx/templates/*.template into /etc/nginx/conf.d/ with envsubst.
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=build /src/dist /usr/share/nginx/html
ENV ORDER_SERVICE_URL=http://order-service:8080
EXPOSE 80
HEALTHCHECK --interval=15s --timeout=3s CMD wget -qO- http://127.0.0.1/healthz || exit 1
