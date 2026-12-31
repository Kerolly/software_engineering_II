import ReactMarkdown from 'react-markdown'

/**
 * Text written by an admin (statements and hints). It must never run code: react-markdown builds React elements,
 * drops unsafe links, and `skipHtml` leaves raw HTML out. Do not add rehype-raw here.
 */
export function Markdown({ children }: { children: string }) {
  return (
    <div className="space-y-2.5 leading-relaxed [&_:not(pre)>code]:rounded-md [&_:not(pre)>code]:bg-neutral [&_:not(pre)>code]:px-1.5 [&_:not(pre)>code]:py-0.5 [&_a]:text-primary [&_a]:underline [&_code]:font-mono [&_code]:text-[0.9em] [&_h1]:text-xl [&_h1]:font-semibold [&_h2]:text-lg [&_h2]:font-semibold [&_h3]:font-semibold [&_ol]:list-decimal [&_ol]:pl-6 [&_pre]:overflow-x-auto [&_pre]:rounded-lg [&_pre]:bg-code [&_pre]:p-3 [&_ul]:list-disc [&_ul]:pl-6">
      {/* An image would be loaded from another server, which then sees every learner that opens the page. */}
      <ReactMarkdown skipHtml disallowedElements={['img']}>
        {children}
      </ReactMarkdown>
    </div>
  )
}
