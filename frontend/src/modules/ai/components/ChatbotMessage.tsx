import { env } from '@/config/env';
import React from 'react';
import Markdown, { type Components } from 'react-markdown';
import remarkBreaks from 'remark-breaks';
import remarkGfm from 'remark-gfm';
import './ChatbotMessage.css';

function safeLink(href: string | undefined): string | undefined {
  if (!href) return undefined;
  try {
    const origin = window.location.origin;
    const url = new URL(href, origin);
    if (url.username || url.password) return undefined;
    if (url.origin === origin && (url.protocol === 'http:' || url.protocol === 'https:')) {
      return url.href;
    }
    if (url.protocol === 'https:' && [env.zaloSupportUrl, env.telegramSupportUrl].includes(url.href)) {
      return url.href;
    }
  } catch {
    // Malformed model-generated URLs are displayed as plain text.
  }
  return undefined;
}

const components: Components = {
  pre: ({ children }) => <pre className="chatbot-code-block">{children}</pre>,
  table: ({ children }) => (
    <div className="chatbot-table-scroll" role="region" aria-label="Bảng thông tin, cuộn ngang để xem thêm" tabIndex={0}>
      <table>{children}</table>
    </div>
  ),
  th: ({ node: _node, ...props }) => <th {...props} scope="col" />,
  a: ({ children, href, title }) => {
    const destination = safeLink(href);
    return destination
      ? <a href={destination} title={title} target="_blank" rel="noopener noreferrer">{children}</a>
      : <span>{children}</span>;
  },
  img: ({ alt }) => <span>{alt}</span>,
};

export const ChatbotMessage: React.FC<{ text: string }> = ({ text }) => (
  <div className="chatbot-message">
    <Markdown remarkPlugins={[remarkGfm, remarkBreaks]} components={components} skipHtml>
      {text}
    </Markdown>
  </div>
);
