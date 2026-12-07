FROM node:20-alpine AS build
WORKDIR /app
COPY package.json .
RUN npm install
COPY . .
RUN npm run build

FROM nginx:alpine
# nginx:alpine fills ${VARS} in templates at startup (Render overrides these defaults)
ENV USER_SERVICE_URL=http://user-service:8081 \
    PRODUCT_SERVICE_URL=http://product-service:8082
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
