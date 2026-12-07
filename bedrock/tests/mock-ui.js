// Imitation of @minecraft/server-ui: forms answer from a queue of scripted responses.
export const FormCancelationReason = { UserBusy: "UserBusy", UserClosed: "UserClosed" };
export const answers = [];
export const shown = [];

class Form {
  constructor(kind) { this.kind = kind; this.buttons = []; this.toggles = []; this._body = ""; }
  title(t) { this._title = t; return this; }
  body(b) { this._body = b; return this; }
  button(t) { this.buttons.push(t); return this; }
  toggle(label, opts) { this.toggles.push({ label, opts }); return this; }
  submitButton() { return this; }
  async show() {
    shown.push(this);
    const a = answers.shift();
    if (a === undefined) return { canceled: true, cancelationReason: FormCancelationReason.UserClosed };
    return typeof a === "function" ? a(this) : a;
  }
}
export class ActionFormData extends Form { constructor() { super("action"); } }
export class ModalFormData extends Form { constructor() { super("modal"); } }
