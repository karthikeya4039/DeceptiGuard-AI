import re
from urllib.parse import urlparse
from fastapi import FastAPI
from pydantic import BaseModel

app = FastAPI(title="DeceptiGuard AI Threat Engine")


class TextPayload(BaseModel):
    sender: str = "Unknown"
    message: str


TRUSTED_DOMAINS = (
    "onlinesbi.sbi",
    "sbi.co.in",
    "hdfcbank.com",
    "icicibank.com",
    "axisbank.com",
    "npci.org.in",
    "github.com",
    "google.com",
    "amazon.in",
    "flipkart.com",
    "irctc.co.in",
)

SUSPICIOUS_TLDS = (".xyz", ".top", ".click", ".tk", ".ml", ".ga", ".cf", ".gq", ".buzz", ".shop")
SHORTENERS = ("bit.ly", "tinyurl.com", "t.co", "rb.gy", "is.gd", "cutt.ly")
BRAND_KEYWORDS = ("sbi", "hdfc", "icici", "upi", "kyc", "epfo", "irctc", "paytm", "gpay", "phonepe", "itd", "indiapost")


def is_trusted_host(host: str) -> bool:
    host = host.lower().strip(".")
    if host.endswith(".gov.in") or host.endswith(".nic.in") or host.endswith(".ac.in"):
        return True
    return any(host == d or host.endswith("." + d) for d in TRUSTED_DOMAINS)


def extract_host(raw_url: str) -> str:
    clean = raw_url.strip(".,;:!?\"'()[]")
    if "[" in clean or "]" in clean:
        return ""
    parsed_input = clean if clean.startswith("http") else f"http://{clean}"
    try:
        return (urlparse(parsed_input).hostname or "").lower()
    except ValueError:
        return ""


@app.get("/")
def health_check():
    return {"status": "online", "engine": "DeceptiGuard AI v2"}


@app.post("/analyze/text")
def analyze_text(payload: TextPayload):
    text = payload.message.strip()
    lower = text.lower()
    score = 0
    reasons = []

    # 1. Extract and evaluate URLs safely (ignoring [REDACTED_*] tokens)
    cleaned_for_urls = re.sub(r"\[redacted_[a-z_]+\]", " ", lower)
    urls = re.findall(r"https?://[^\s\]]+|(?:[a-z0-9-]+\.)+(?:com|in|sbi|xyz|top|click|ly|org|net|gov)(?:/[^\s\]]*)?", cleaned_for_urls)
    has_untrusted_url = False

    for raw_url in urls:
        host = extract_host(raw_url)
        if not host:
            continue

        if is_trusted_host(host):
            score = max(0, score - 15)
            reasons.append(f"Verified official domain ({host})")
        else:
            has_untrusted_url = True
            if any(s in host for s in SHORTENERS):
                score += 45
                reasons.append(f"Hidden redirect via URL shortener ({host})")
            if any(host.endswith(tld) for tld in SUSPICIOUS_TLDS):
                score += 45
                reasons.append(f"High-risk top-level domain ({host})")
            if any(brand in host for brand in BRAND_KEYWORDS):
                score += 45
                reasons.append(f"Lookalike brand impersonation domain ({host})")
            if raw_url.startswith("http://"):
                score += 10
                reasons.append("Unencrypted HTTP link")

    # 2. Check high-risk scam patterns
    if any(k in lower for k in ["otp", "[redacted_otp]", "pin", "cvv"]) and any(
        w in lower for w in ["share", "confirm", "verify", "update", "blocked", "suspended", "kyc"]
    ):
        score += 50
        reasons.append("Requests sensitive OTP/PIN alongside account threat")

    if any(k in lower for k in ["kyc", "pan update", "account blocked", "account suspended", "disconnected tonight"]):
        score += 35
        reasons.append("Urgent account/service suspension scare tactic")

    if any(k in lower for k in ["cashback", "lottery", "won rs", "earn rs", "refund of rs", "claim reward"]):
        score += 30
        reasons.append("Unsolicited financial reward or refund lure")

    if "call" in lower and ("[redacted_phone]" in lower or re.search(r"\b[6-9]\d{9}\b", lower)):
        if has_untrusted_url or any(w in lower for w in ["disconnected", "kyc", "blocked", "urgent", "whatsapp"]):
            score += 30
            reasons.append("Urges calling an unverified personal mobile number")

    # 3. Legitimate transaction / delivery signals reduce false positives
    if re.search(r"\b(ref no|utr|pnr|order #)\b", lower) and not has_untrusted_url:
        score = max(0, score - 25)
        reasons.append("Contains standard transaction/booking reference")

    score = min(100, max(0, score))

    if score >= 70:
        severity = "HIGH RISK"
    elif score >= 40:
        severity = "SUSPICIOUS"
    else:
        severity = "SAFE"

    if not reasons:
        reasons.append("No malicious indicators or phishing patterns detected")

    return {
        "threat_score": score,
        "severity": severity,
        "reasons": reasons,
    }