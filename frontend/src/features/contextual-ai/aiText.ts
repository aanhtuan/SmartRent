/** HTML is read in an inert template; no provider markup, attributes or URLs enter the page. */
export function readableAiText(value: string): string {
  if (!/<\/?[a-z][\s\S]*?>|&(?:#\d+|#x[\da-f]+|amp|lt|gt|quot|apos|nbsp);/i.test(value)) return value.trim();
  const template = document.createElement('template');
  template.innerHTML = value;
  template.content.querySelectorAll('script,style,iframe,object,embed,svg,math,template').forEach(node => node.remove());
  function read(node: Node): string {
    if (node.nodeType === Node.TEXT_NODE) return node.textContent ?? '';
    const text = Array.from(node.childNodes).map(read).join('');
    const tag = node.nodeName.toLowerCase();
    if (tag === 'br') return '\n';
    if (tag === 'li') return `\n- ${text.trim()}\n`;
    if (/^h[1-6]$/.test(tag)) return `\n\n### ${text.trim()}\n\n`;
    if (['p', 'div', 'section', 'article', 'blockquote', 'ul', 'ol', 'tr'].includes(tag)) return `\n\n${text.trim()}\n\n`;
    if (['td', 'th'].includes(tag)) return `${text}  `;
    if (['strong', 'b'].includes(tag)) return `**${text}**`;
    return text;
  }
  return Array.from(template.content.childNodes).map(read).join('').replace(/\n[ \t]+/g, '\n').replace(/\n{3,}/g, '\n\n').trim();
}

export function draftAiText(value: string): string {
  return readableAiText(value)
    .replace(/^\s*```[^\n]*$/gm, '')
    .replace(/^\s*#{1,6}\s+/gm, '')
    .replace(/\*\*([^*]+)\*\*|__([^_]+)__/g, (_, bold, underline) => bold ?? underline)
    .replace(/`([^`]+)`/g, '$1')
    .replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1')
    .trim();
}
