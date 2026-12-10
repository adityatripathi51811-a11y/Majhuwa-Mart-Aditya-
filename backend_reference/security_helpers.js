const crypto = require("node:crypto");

const OWNER_EMAIL = "adityatripathi51811@gmail.com";
const SCRYPT_KEY_LEN = 64;

function normalizeMobile(mobile) {
  const digits = String(mobile || "").replace(/\D/g, "");
  return digits.length > 10 ? digits.slice(-10) : digits;
}

function validateStrongPassword(password) {
  const pw = String(password || "");
  if (pw.length < 10) return "Password must be at least 10 characters.";
  if (!/[A-Z]/.test(pw)) return "Password must contain an uppercase letter.";
  if (!/[a-z]/.test(pw)) return "Password must contain a lowercase letter.";
  if (!/[0-9]/.test(pw)) return "Password must contain a digit.";
  if (!/[^A-Za-z0-9]/.test(pw)) return "Password must contain a special character.";
  return null;
}

function hashPasswordScrypt(password, saltHex = crypto.randomBytes(16).toString("hex")) {
  const derived = crypto.scryptSync(String(password), Buffer.from(saltHex, "hex"), SCRYPT_KEY_LEN, {
    N: 16384,
    r: 8,
    p: 1,
  });
  return `scrypt$${saltHex}$${derived.toString("hex")}`;
}

function verifyPasswordScrypt(password, storedHash) {
  const parts = String(storedHash || "").split("$");
  if (parts.length !== 3 || parts[0] !== "scrypt") return false;
  const [, saltHex, expectedHex] = parts;
  const candidate = crypto.scryptSync(String(password), Buffer.from(saltHex, "hex"), SCRYPT_KEY_LEN, {
    N: 16384,
    r: 8,
    p: 1,
  });
  const expectedBuf = Buffer.from(expectedHex, "hex");
  if (candidate.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(candidate, expectedBuf);
}

function hashOtpSha256(otpCode, mobileDigits, saltHex = crypto.randomBytes(12).toString("hex")) {
  const digest = crypto
    .createHash("sha256")
    .update(`${saltHex}:${normalizeMobile(mobileDigits)}:${String(otpCode).trim()}`)
    .digest("hex");
  return `sha256$${saltHex}$${digest}`;
}

function verifyOtpSha256(otpCode, mobileDigits, storedHash) {
  const parts = String(storedHash || "").split("$");
  if (parts.length !== 3 || parts[0] !== "sha256") return false;
  const [, saltHex, expectedHex] = parts;
  const candidateHex = crypto
    .createHash("sha256")
    .update(`${saltHex}:${normalizeMobile(mobileDigits)}:${String(otpCode).trim()}`)
    .digest("hex");
  const candidateBuf = Buffer.from(candidateHex, "hex");
  const expectedBuf = Buffer.from(expectedHex, "hex");
  if (candidateBuf.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(candidateBuf, expectedBuf);
}

function isDesignatedOwnerCaller(authToken) {
  if (!authToken) return false;
  const email = String(authToken.email || "").toLowerCase();
  return Boolean(authToken.email_verified) && email === OWNER_EMAIL;
}

module.exports = {
  OWNER_EMAIL,
  normalizeMobile,
  validateStrongPassword,
  hashPasswordScrypt,
  verifyPasswordScrypt,
  hashOtpSha256,
  verifyOtpSha256,
  isDesignatedOwnerCaller,
};
