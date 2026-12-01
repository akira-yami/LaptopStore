const mediaTypes = new Map([
  ['avif', 'image/avif'],
  ['bmp', 'image/bmp'],
  ['gif', 'image/gif'],
  ['ico', 'image/x-icon'],
  ['jpeg', 'image/jpeg'],
  ['jpg', 'image/jpeg'],
  ['png', 'image/png'],
  ['svg', 'image/svg+xml'],
  ['tiff', 'image/tiff'],
  ['webp', 'image/webp'],
]);

function mediaKey(pathname) {
  if (/%2f/i.test(pathname)) return '';
  try {
    const key = decodeURIComponent(pathname.slice(1));
    if (/[\\\u0000-\u001f\u007f]/u.test(key)) return '';
    if (key.split('/').some((part) => !part || part === '.' || part === '..')) return '';
    return key === 'favicon.svg' || /^(uploads\/products|images|docs)\//.test(key) ? key : '';
  } catch {
    return '';
  }
}

function uncached(status, headers = {}) {
  return new Response(null, { status, headers: { 'Cache-Control': 'no-store', ...headers } });
}

export default {
  async fetch(request, env, ctx) {
    const { method } = request;
    if (method !== 'GET' && method !== 'HEAD') return uncached(405, { Allow: 'GET, HEAD' });

    const url = new URL(request.url);
    const key = mediaKey(url.pathname);
    const contentType = mediaTypes.get(key.slice(key.lastIndexOf('.') + 1).toLowerCase());
    if (!key || !contentType) return uncached(404);

    url.pathname = '/' + key.split('/').map(encodeURIComponent).join('/');
    url.search = '';
    const cacheKey = new Request(url);
    const cached = await caches.default.match(cacheKey);
    if (cached) {
      const headers = new Headers(cached.headers);
      headers.set('X-Media-Cache', 'HIT');
      return new Response(method === 'HEAD' ? null : cached.body, { headers });
    }

    const object = method === 'HEAD' ? await env.MEDIA.head(key) : await env.MEDIA.get(key);
    if (!object) return uncached(404);

    const headers = {
      'Access-Control-Allow-Origin': '*',
      'Cache-Control': 'public, max-age=3600, s-maxage=86400',
      'Content-Length': String(object.size),
      'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; sandbox",
      'Content-Type': contentType,
      ETag: object.httpEtag,
      'Last-Modified': object.uploaded.toUTCString(),
      'X-Content-Type-Options': 'nosniff',
      'X-Media-Cache': 'MISS',
    };
    const response = new Response(method === 'HEAD' ? null : object.body, { headers });
    if (method === 'GET') {
      ctx.waitUntil(caches.default.put(cacheKey, response.clone()).catch((error) => {
        console.error(JSON.stringify({ message: 'Media cache write failed', key, error: String(error) }));
      }));
    }
    return response;
  },
};
