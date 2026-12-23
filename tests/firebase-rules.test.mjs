import assert from 'node:assert/strict';
import { after, before, beforeEach, test } from 'node:test';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, doc, getDoc, getDocs, query, setDoc, where } from 'firebase/firestore';
import { get, ref, set } from 'firebase/database';

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const projectId = 'demo-andam';

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId,
    firestore: {
      rules: readFileSync(path.join(repoRoot, 'firestore.rules'), 'utf8'),
    },
    database: {
      rules: readFileSync(path.join(repoRoot, 'database.rules.json'), 'utf8'),
    },
  });
});

after(async () => {
  await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.clearDatabase();
});

const validProfile = {
  displayName: 'Ana Dela Cruz',
  createdAt: 1,
  favorites: [],
};

const validContact = {
  name: 'Ana Dela Cruz',
  phone: '09171234567',
  relationship: 'Sister',
  notes: 'Davao City',
  createdAt: 1,
  updatedAt: 1,
};

test('announcements: guests read published advisories but not drafts', async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'announcements/published'), { status: 'published' });
    await setDoc(doc(db, 'announcements/draft'), { status: 'draft' });
  });

  const guestDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(guestDb, 'announcements/published')));
  await assertFails(getDoc(doc(guestDb, 'announcements/draft')));
});

test('evacuation centers: guests read verified centers but cannot write them', async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), 'evacuation_centers/center1'), {
      name: 'Evacuation Center',
      verificationStatus: 'Verified',
    });
  });

  const guestDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(guestDb, 'evacuation_centers/center1')));
  await assertFails(setDoc(doc(guestDb, 'evacuation_centers/center1'), { name: 'Fake Center' }));
});

test('evacuation centers: guests read Verified and Approved but not unverified centers', async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'evacuation_centers/verified'), { verificationStatus: 'Verified' });
    await setDoc(doc(db, 'evacuation_centers/approved'), { verificationStatus: 'Approved' });
    await setDoc(doc(db, 'evacuation_centers/pending'), { verificationStatus: 'Awaiting Verification' });
    await setDoc(doc(db, 'evacuation_centers/missing'), { name: 'No status' });
  });

  const guestDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(guestDb, 'evacuation_centers/verified')));
  await assertSucceeds(getDoc(doc(guestDb, 'evacuation_centers/approved')));
  await assertFails(getDoc(doc(guestDb, 'evacuation_centers/pending')));
  await assertFails(getDoc(doc(guestDb, 'evacuation_centers/missing')));
});

test('evacuation centers: the app filtered list query works for guests', async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'evacuation_centers/verified'), { verificationStatus: 'Verified' });
    await setDoc(doc(db, 'evacuation_centers/approved'), { verificationStatus: 'Approved' });
    await setDoc(doc(db, 'evacuation_centers/pending'), { verificationStatus: 'Awaiting Verification' });
  });

  const guestDb = testEnv.unauthenticatedContext().firestore();
  const snapshot = await assertSucceeds(getDocs(query(
    collection(guestDb, 'evacuation_centers'),
    where('verificationStatus', 'in', ['Verified', 'Approved']),
  )));
  assert.equal(snapshot.size, 2);
});

test('evacuation centers: an active admin can read all centers', async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await setDoc(doc(db, 'admins/admin1'), { active: true, role: 'admin' });
    await setDoc(doc(db, 'evacuation_centers/verified'), { verificationStatus: 'Verified' });
    await setDoc(doc(db, 'evacuation_centers/pending'), { verificationStatus: 'Awaiting Verification' });
    await setDoc(doc(db, 'evacuation_centers/missing'), { name: 'No status' });
  });

  const adminDb = testEnv.authenticatedContext('admin1').firestore();
  const snapshot = await assertSucceeds(getDocs(collection(adminDb, 'evacuation_centers')));
  assert.equal(snapshot.size, 3);
});

test('users: a signed-in user manages only their own profile document', async () => {
  const db = testEnv.authenticatedContext('alice').firestore();

  await assertSucceeds(setDoc(doc(db, 'users/alice'), validProfile));
  await assertSucceeds(getDoc(doc(db, 'users/alice')));
  await assertFails(getDoc(doc(db, 'users/bob')));
  await assertFails(setDoc(doc(db, 'users/bob'), validProfile));
});

test('users: profile writes reject fields outside the allowed schema', async () => {
  const db = testEnv.authenticatedContext('alice').firestore();

  await assertFails(setDoc(doc(db, 'users/alice'), { ...validProfile, isAdmin: true }));
  await assertFails(setDoc(doc(db, 'users/alice'), { ...validProfile, displayName: 42 }));
  await assertFails(setDoc(doc(db, 'users/alice'), { ...validProfile, favorites: 'center1' }));
});

test('official records: only an active admin can write them', async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), 'admins/admin1'), { active: true, role: 'superadmin' });
  });

  const adminDb = testEnv.authenticatedContext('admin1').firestore();
  const residentDb = testEnv.authenticatedContext('resident1').firestore();

  await assertSucceeds(setDoc(doc(adminDb, 'evacuation_centers/center1'), { name: 'Evacuation Center' }));
  await assertFails(setDoc(doc(residentDb, 'evacuation_centers/center1'), { name: 'Fake Center' }));
});

test('default deny: unknown collections reject reads and writes', async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const residentDb = testEnv.authenticatedContext('resident1').firestore();

  await assertFails(getDoc(doc(guestDb, 'secrets/item1')));
  await assertFails(setDoc(doc(residentDb, 'secrets/item1'), { value: 1 }));
});

test('contacts: the owner writes and reads their own contact', async () => {
  const db = testEnv.authenticatedContext('alice').database();
  const contactRef = ref(db, 'users/alice/contacts/contact1');

  await assertSucceeds(set(contactRef, validContact));
  await assertSucceeds(get(contactRef));
});

test('contacts: invalid contact data is rejected', async () => {
  const db = testEnv.authenticatedContext('alice').database();
  const contactRef = ref(db, 'users/alice/contacts/contact1');
  const { phone, ...withoutPhone } = validContact;

  await assertFails(set(contactRef, withoutPhone));
  await assertFails(set(contactRef, { ...validContact, name: '' }));
  await assertFails(set(contactRef, { ...validContact, nickname: 'Ana' }));
});

test('contacts: another user cannot read or write them', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').database();
  const bobDb = testEnv.authenticatedContext('bob').database();
  const contactRef = ref(aliceDb, 'users/alice/contacts/contact1');

  await assertSucceeds(set(contactRef, validContact));
  await assertFails(get(ref(bobDb, 'users/alice/contacts/contact1')));
  await assertFails(set(ref(bobDb, 'users/alice/contacts/contact1'), validContact));
});
