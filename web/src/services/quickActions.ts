export function sanitizePhoneNumber(raw: string): string {
  return raw.replace(/[^\d+]/g, '');
}

export function buildPhoneUrl(phone: string): string {
  const cleaned = sanitizePhoneNumber(phone);
  return cleaned ? `tel:${cleaned}` : '#';
}

export function buildWhatsAppUrl(phone: string, message?: string): string {
  const digitsOnly = phone.replace(/\D/g, '');
  if (!digitsOnly) return 'https://wa.me/';
  const base = `https://wa.me/${digitsOnly}`;
  if (message && message.trim()) {
    return `${base}?text=${encodeURIComponent(message.trim())}`;
  }
  return base;
}

export function buildMapsUrl(query: string): string {
  const target = query.trim() || 'pharmacy near me';
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(target)}`;
}

export function buildEmailUrl(email: string, subject?: string, body?: string): string {
  const params = new URLSearchParams();
  if (subject?.trim()) params.set('subject', subject.trim());
  if (body?.trim()) params.set('body', body.trim());
  const query = params.toString();
  return `mailto:${encodeURIComponent(email.trim())}${query ? `?${query}` : ''}`;
}
