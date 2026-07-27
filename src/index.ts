import NativePickContact from './NativePickContact';

export type Contact = {
  name: string;
  phone: string;
  givenName?: string;
  familyName?: string;
  email?: string;
  thumbnailUri?: string;
};

export function pickContact(): Promise<Contact | null> {
  return NativePickContact.pickContact();
}
