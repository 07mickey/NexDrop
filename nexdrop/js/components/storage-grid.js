/**
 * ============================================================================
 * STORAGE SHELF GRID COMPONENT
 * Implements "A place, not a guess" storage visual grid from Untitled.pdf (Page 4)
 * ============================================================================
 */

export class StorageGrid {
  constructor(containerElement, options = {}) {
    this.container = typeof containerElement === 'string'
      ? document.querySelector(containerElement)
      : containerElement;
    this.shelves = options.shelves || [
      { id: 'Shelf A-12', resident: 'Ananya Shah · A-402', status: 'Occupied · Amazon NX-24081', occupied: true },
      { id: 'Shelf B-04', resident: 'Ananya Shah · A-402', status: 'Occupied · Myntra NX-24080', occupied: true },
      { id: 'Shelf A-09', resident: 'Kabir Rao · A-706', status: 'Occupied · Amazon NX-24079', occupied: true },
      { id: 'Shelf C-02', resident: 'Mira Patel · B-203', status: 'Occupied · Flipkart NX-24078', occupied: true },
      { id: 'Shelf B-11', resident: 'Vacant', status: 'Available for intake', occupied: false },
      { id: 'Shelf C-05', resident: 'Vacant', status: 'Available for intake', occupied: false },
    ];
    this.render();
  }

  updateShelves(newShelves) {
    this.shelves = newShelves;
    this.render();
  }

  render() {
    if (!this.container) return;

    const itemsHtml = this.shelves.map(s => `
      <div class="nd-shelf-box ${s.occupied ? 'occupied' : ''}">
        <span class="nd-shelf-id">${s.id}</span>
        <span class="nd-shelf-resident">${s.resident}</span>
        <span class="nd-shelf-status">${s.status}</span>
      </div>
    `).join('');

    this.container.innerHTML = `
      <div class="nd-shelf-container">
        <div style="display: flex; align-items: center; justify-content: space-between;">
          <h3 style="font-family: var(--nd-font-display); font-size: 1.05rem; font-weight: 700;">A place, not a guess</h3>
          <span style="font-family: var(--nd-font-mono); font-size: 0.72rem; color: var(--nd-color-olive-green); font-weight: 600;">ACTIVE STORAGE</span>
        </div>
        <p style="font-size: 0.8rem; color: var(--nd-color-deep-olive); margin-top: 2px;">Assigned shelf locations at front desk vault.</p>
        <div class="nd-shelf-grid">
          ${itemsHtml}
        </div>
      </div>
    `;
  }
}
