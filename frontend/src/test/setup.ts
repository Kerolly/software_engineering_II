import '@testing-library/jest-dom/vitest'

// jsdom has no modal dialogs and no popovers. These cover only what the components call.
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  this.open = true
}
HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
  this.open = false
}
HTMLElement.prototype.hidePopover ??= () => undefined
