/** Paper of 80 mm, black on white. The dialog shows the receipt with the same rules (see its styles). */
const PRINT_STYLES = `
  @page { size: 80mm auto; margin: 4mm; }
  body { margin: 0; color: #000; background: #fff; font: 12px/1.45 Arial, sans-serif; }
  .company, .thanks { text-align: center; }
  .company strong { font-size: 15px; }
  p { margin: 0; }
  .meta, .amounts { margin: 8px 0; padding-top: 8px; border-top: 1px dashed #000; }
  .row { display: flex; justify-content: space-between; gap: 8px; }
  .row span:last-child { white-space: nowrap; }
  .items { margin: 8px 0; padding: 8px 0 0; border-top: 1px dashed #000; list-style: none; }
  .items li { margin-bottom: 4px; }
  .total { margin: 4px 0; font-size: 16px; font-weight: 700; }
`;

/**
 * Prints the receipt alone, whatever the page around it. The element already drawn by Angular is copied, not
 * rebuilt from text: nothing typed by a user is ever read as HTML.
 */
export function printReceipt(receipt: HTMLElement, document: Document): void {
  const frame = document.createElement('iframe');
  frame.setAttribute('aria-hidden', 'true');
  frame.style.cssText = 'position:fixed;width:0;height:0;border:0;';
  document.body.appendChild(frame);

  const view = frame.contentWindow;
  const page = frame.contentDocument;
  if (!view || !page) {
    frame.remove();
    return;
  }
  const style = page.createElement('style');
  style.textContent = PRINT_STYLES;
  page.head.appendChild(style);
  page.body.appendChild(page.importNode(receipt, true));
  view.addEventListener('afterprint', () => setTimeout(() => frame.remove()));
  view.focus();
  view.print();
}
