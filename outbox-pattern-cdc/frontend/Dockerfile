# Build stage: type-check and bundle the React app.
FROM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Runtime stage: unprivileged nginx (uid 101, listens on 8080) serving the bundle and proxying /api.
FROM nginxinc/nginx-unprivileged:1.27-alpine
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /src/dist /usr/share/nginx/html
# Resolved at container start by the image's envsubst entrypoint.
ENV BACKEND_HOST=order-service-cdc BACKEND_PORT=8091
EXPOSE 8080
