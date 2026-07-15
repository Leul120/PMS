# Multi-stage build for Next.js frontend (Debian/glibc for reliable Next SWC)

# Stage 1: Dependencies
FROM node:18-bookworm-slim AS deps
WORKDIR /app
COPY package.json ./
RUN npm install

# Stage 2: Builder
FROM node:18-bookworm-slim AS builder
WORKDIR /app

ARG API_GATEWAY_URL
ENV API_GATEWAY_URL=${API_GATEWAY_URL:-http://api-gateway:8080}

COPY --from=deps /app/node_modules ./node_modules
COPY . .

ARG CACHEBUST=returns-reports-wms-20260718c
RUN echo "cachebust=$CACHEBUST" >/dev/null && test -f app/inventory/page.tsx && test -f app/inventory/ops/page.tsx
RUN mkdir -p public

ENV NEXT_TELEMETRY_DISABLED=1
RUN npm run build

# Stage 3: Production runner
FROM node:18-bookworm-slim AS runner
WORKDIR /app

ENV NODE_ENV=production
ENV NEXT_TELEMETRY_DISABLED=1

RUN addgroup --system --gid 1001 nodejs \
 && adduser --system --uid 1001 --ingroup nodejs nextjs

COPY --from=builder /app/public ./public
COPY --from=builder --chown=nextjs:nodejs /app/.next/standalone ./
COPY --from=builder --chown=nextjs:nodejs /app/.next/static ./.next/static

USER nextjs
EXPOSE 3000
ENV PORT=3000
ENV HOSTNAME=0.0.0.0

CMD ["node", "server.js"]
