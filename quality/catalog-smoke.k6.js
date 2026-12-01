import http from 'k6/http';
import { check, sleep } from 'k6';

const api = 'http://127.0.0.1:8081/api/v1';
const catalogPath = '/products/search?status=ACTIVE&size=5';

export const options = {
  vus: 5,
  duration: '20s',
  maxRedirects: 0,
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<600'],
    checks: ['rate>0.99'],
  },
};

export function setup() {
  const response = http.get(api + catalogPath);
  const count = response.status === 200 ? response.json('totalElements') : 0;
  if (!Number.isInteger(count) || count <= 0) {
    throw new Error('Local catalog must return at least one active product.');
  }
  return { count };
}

export default function ({ count }) {
  const list = http.get(api + catalogPath, { tags: { name: 'catalog-search' } });
  check(list, {
    'catalog status is 200': (response) => response.status === 200,
    'catalog returns an exact total': (response) => response.status === 200 && response.json('totalElements') === count,
  });

  const answer = http.post(api + '/chatbot/contextual-chat', JSON.stringify({
    query: 'Hiện tại shop có bao nhiêu sản phẩm laptop?',
    conversationId: `k6-${__VU}-${__ITER}-${Date.now()}`,
    variantIds: [],
  }), { headers: { 'Content-Type': 'application/json' }, tags: { name: 'ladux-catalog-count' } });
  check(answer, {
    'Ladux status is 200': (response) => response.status === 200,
    'Ladux count matches catalog': (response) => response.status === 200
      && response.json('text').includes(`**${count} mẫu laptop**`),
  });
  sleep(0.5);
}
