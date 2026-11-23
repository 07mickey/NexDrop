/**
 * ============================================================================
 * SEGMENTED OTP INPUT COMPONENT
 * Implements smooth auto-advancing segmented OTP inputs from Untitled.pdf
 * (Pages 1, 12, 13, 22, 44)
 * ============================================================================
 */

export class SegmentedOtpInput {
  constructor(containerElement, options = {}) {
    this.container = typeof containerElement === 'string'
      ? document.querySelector(containerElement)
      : containerElement;
    this.length = options.length || 6;
    this.onChange = options.onChange || (() => {});
    this.onComplete = options.onComplete || (() => {});
    this.name = options.name || 'otpDigit';
    this.render();
  }

  render() {
    if (!this.container) return;

    let inputsHtml = '';
    for (let i = 0; i < this.length; i++) {
      inputsHtml += `
        <input type="text"
               class="nd-otp-digit"
               name="${this.name}_${i}"
               data-index="${i}"
               maxlength="1"
               inputmode="numeric"
               autocomplete="off"
               pattern="[0-9]*" />
      `;
    }

    this.container.innerHTML = `
      <div class="nd-otp-digits-container">
        ${inputsHtml}
      </div>
    `;

    this.inputs = Array.from(this.container.querySelectorAll('.nd-otp-digit'));
    this.attachEvents();
  }

  attachEvents() {
    this.inputs.forEach((input, index) => {
      input.addEventListener('input', (e) => {
        const val = e.target.value.replace(/\D/g, '');
        e.target.value = val;

        if (val && index < this.length - 1) {
          this.inputs[index + 1].focus();
        }

        const fullVal = this.getValue();
        this.onChange(fullVal);
        if (fullVal.length === this.length) {
          this.onComplete(fullVal);
        }
      });

      input.addEventListener('keydown', (e) => {
        if (e.key === 'Backspace' && !input.value && index > 0) {
          this.inputs[index - 1].focus();
          this.inputs[index - 1].value = '';
          this.onChange(this.getValue());
        }
      });

      input.addEventListener('paste', (e) => {
        e.preventDefault();
        const pasteData = (e.clipboardData || window.clipboardData).getData('text').replace(/\D/g, '');
        if (!pasteData) return;

        pasteData.slice(0, this.length).split('').forEach((char, i) => {
          if (this.inputs[i]) {
            this.inputs[i].value = char;
          }
        });

        const nextIndex = Math.min(pasteData.length, this.length - 1);
        this.inputs[nextIndex].focus();

        const fullVal = this.getValue();
        this.onChange(fullVal);
        if (fullVal.length === this.length) {
          this.onComplete(fullVal);
        }
      });
    });
  }

  getValue() {
    return this.inputs.map(i => i.value).join('');
  }

  setValue(str) {
    if (!str) {
      this.inputs.forEach(i => i.value = '');
      return;
    }
    const chars = str.toString().replace(/\D/g, '').split('');
    this.inputs.forEach((input, idx) => {
      input.value = chars[idx] || '';
    });
    this.onChange(this.getValue());
  }

  focus() {
    if (this.inputs && this.inputs[0]) {
      this.inputs[0].focus();
    }
  }
}
