import React from 'react';
import Markdown, { type Components } from 'react-markdown';
import remarkBreaks from 'remark-breaks';
import remarkGfm from 'remark-gfm';
import './ChatbotMessage.css';

const components: Components = {
  table: ({ children }) => (
    <div className="chatbot-table-scroll" role="region" aria-label="Bảng thông tin, cuộn ngang để xem thêm" tabIndex={0}>
      <table>{children}</table>
    </div>
  ),
  th: ({ node: _node, ...props }) => <th {...props} scope="col" />,
  a: ({ children, href, title }) =>
    href ? (
      <a href={href} title={title} target="_blank" rel="noopener noreferrer">
        {children}
      </a>
    ) : (
      <span>{children}</span>
    ),
  img: ({ alt }) => <span>{alt}</span>,
};

export const ChatbotMessage: React.FC<{ text: string }> = ({ text }) => (
  <div className="chatbot-message">
    <Markdown remarkPlugins={[remarkGfm, remarkBreaks]} components={components} skipHtml>
      {text}
    </Markdown>
  </div>
);
