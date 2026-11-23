/**
 * ============================================================================
 * ARCHITECTURAL TOWER WAYFINDING COMPONENT
 * Implements the signature Tower A elevation schematic from Untitled.pdf
 * (Pages 1, 2, 5, 20, 22, 23, 26)
 * ============================================================================
 */

export class TowerWayfinding {
  constructor(containerElement, options = {}) {
    this.container = typeof containerElement === 'string'
      ? document.querySelector(containerElement)
      : containerElement;
    this.highlightedFloor = options.highlightedFloor || 4;
    this.activeTag = options.activeTag || 'A-402 · Your home';
    this.floors = [
      { id: 7, label: '07', tag: 'A-706 / Kabir Rao' },
      { id: 6, label: '06', tag: 'A-601 / Penthouse' },
      { id: 5, label: '05', tag: 'A-502 / Dev Mehta' },
      { id: 4, label: '04', tag: 'A-402 / Ananya Shah (Home)' },
      { id: 3, label: '03', tag: 'A-304 / Vikram Sen' },
      { id: 2, label: '02', tag: 'B-203 / Mira Patel' },
      { id: 1, label: '01', tag: 'A-101 / Community Gym' },
      { id: 0, label: 'G / LOBBY', tag: 'Reception & Storage' },
    ];
    this.render();
  }

  setHighlight(floorId, customTag = null) {
    this.highlightedFloor = parseInt(floorId, 10);
    if (customTag) this.activeTag = customTag;
    this.render();
  }

  render() {
    if (!this.container) return;

    const rowsHtml = this.floors.map(f => {
      const isHigh = f.id === this.highlightedFloor;
      return `
        <div class="nd-tower-level-row ${isHigh ? 'highlighted' : ''}" data-floor="${f.id}" title="${f.tag}">
          <div style="display: flex; align-items: center; gap: 8px;">
            <span class="nd-level-num">${f.label}</span>
            ${isHigh ? `<span style="font-size: 0.75rem;">📦</span>` : ''}
          </div>
          <span class="nd-level-tag">${isHigh ? (this.activeTag || f.tag) : f.tag}</span>
        </div>
      `;
    }).join('');

    this.container.innerHTML = `
      <div class="nd-tower-header">
        <span class="nd-tower-title">Tower A Wayfinding</span>
        <span style="font-family: var(--nd-font-mono); font-size: 0.72rem; color: var(--nd-color-soft-sand);">LIFT CORE ACTIVE</span>
      </div>
      <div class="nd-tower-levels">
        ${rowsHtml}
      </div>
    `;

    // Add click handler to preview levels
    this.container.querySelectorAll('.nd-tower-level-row').forEach(row => {
      row.addEventListener('click', () => {
        const fl = parseInt(row.dataset.floor, 10);
        this.setHighlight(fl);
      });
    });
  }
}
