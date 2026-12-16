/** Everything the page says. Add a language by adding a column. */
const ENGLISH = {
  connecting: "Connecting…",
  again: "Try again",
  unreachable: "The phone cannot be reached. Check that both are on the same Wi-Fi.",
  reconnecting: "Disconnected. Reconnecting…",
  compare: "Does your phone show the same number?",
  allow: "If it does, tap Allow on the phone.",
  expired: "This code is no longer valid. Scan the one on your phone now.",
  unsupported: "This browser cannot show the desktop. Try a current Chrome, Edge, Firefox or Safari.",
  unsupportedCable: "This browser cannot show the desktop over USB. Try a current Chrome or Edge.",
  busy: "The phone is busy with another request. Wait half a minute and try again.",
  refused: "The phone did not allow this connection.",
  failed: "Could not connect to the phone.",
  fullLink: "Open the full link shown by Deskwizer.",
  sound: "Click or tap the desktop to turn on sound",
  desktop: "Phone desktop",
  keyboard: "Keyboard",
};

const HINDI: typeof ENGLISH = {
  connecting: "जुड़ रहा है…",
  again: "फिर कोशिश करें",
  unreachable: "फ़ोन तक नहीं पहुँच पा रहे। देखें कि दोनों एक ही वाई-फ़ाई पर हैं।",
  reconnecting: "संपर्क टूट गया। फिर से जुड़ रहा है…",
  compare: "क्या आपके फ़ोन पर भी यही नंबर दिख रहा है?",
  allow: "अगर हाँ, तो फ़ोन पर “अनुमति दें” दबाएँ।",
  expired: "यह कोड अब काम नहीं करता। फ़ोन पर अभी दिख रहा कोड स्कैन करें।",
  unsupported: "यह ब्राउज़र डेस्कटॉप नहीं दिखा सकता। Chrome, Edge, Firefox या Safari का नया संस्करण आज़माएँ।",
  unsupportedCable: "यह ब्राउज़र USB से डेस्कटॉप नहीं दिखा सकता। Chrome या Edge का नया संस्करण आज़माएँ।",
  busy: "फ़ोन दूसरे अनुरोध में व्यस्त है। आधा मिनट रुककर फिर कोशिश करें।",
  refused: "फ़ोन ने जुड़ने की अनुमति नहीं दी।",
  failed: "फ़ोन से नहीं जुड़ सके।",
  fullLink: "Deskwizer का दिखाया हुआ पूरा लिंक खोलें।",
  sound: "आवाज़ चालू करने के लिए डेस्कटॉप पर क्लिक या टैप करें",
  desktop: "फ़ोन का डेस्कटॉप",
  keyboard: "कीबोर्ड",
};

const LANGUAGES = new Map([["en", ENGLISH], ["hi", HINDI]]);

/** The first language of the browser that we have. */
export const language = navigator.languages.map((tag) => tag.slice(0, 2).toLowerCase()).find((tag) => LANGUAGES.has(tag)) ?? "en";
export const words = LANGUAGES.get(language) ?? ENGLISH;
