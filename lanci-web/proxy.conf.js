// Dev proxy: the browser talks to one origin (localhost:4200), so the refresh cookie needs no CORS.
// Point it at the reverse proxy (http://localhost:8080) or directly at identity-service.
const target = process.env.LANCI_API || 'http://localhost:8081';

// Company pages, opportunities, applications and portfolios are served by marketplace-service.
const market = process.env.LANCI_MARKET_API || 'http://localhost:8083';

// The assistant is its own service (ai-service, FastAPI).
const ai = process.env.LANCI_AI_API || 'http://localhost:8084';

module.exports = {
  '/api/v1/ai': { target: ai, secure: false },
  '/api/v1/opportunities': { target: market, secure: false },
  '/api/v1/company': { target: market, secure: false },
  '/api/v1/business': { target: market, secure: false },
  '/api/v1/applications': { target: market, secure: false },
  '/api/v1/portfolio': { target: market, secure: false },
  '/api/v1/reviews': { target: market, secure: false },
  '/api': { target, secure: false },
  '/.well-known': { target, secure: false },
};
