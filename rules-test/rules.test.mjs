// Checks firestore.rules against the Firestore emulator (port 8080).
// Run: firebase emulators:start --only firestore  (from repo root), then: npm test
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, deleteDoc, addDoc, collection, getDocs, serverTimestamp } from 'firebase/firestore';

let env;
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-fitpals-rules',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(async () => env.cleanup());
beforeEach(async () => env.clearFirestore());

const me = () => env.authenticatedContext('alice').firestore();
const other = () => env.authenticatedContext('bob').firestore();
const anon = () => env.unauthenticatedContext().firestore();
const profile = { name: 'Alice', gender: 'FEMALE', look: { skin: 1 }, days: { '2026-12-04': ['FITNESS'] } };

test('owner can write own profile, others can read but not write it', async () => {
  await assertSucceeds(setDoc(doc(me(), 'users/alice'), profile));
  await assertSucceeds(getDoc(doc(other(), 'users/alice')));
  await assertFails(setDoc(doc(other(), 'users/alice'), profile));
  await assertFails(getDoc(doc(anon(), 'users/alice')));
});

test('profile shape is limited', async () => {
  await assertFails(setDoc(doc(me(), 'users/alice'), { ...profile, admin: true }));
  await assertFails(setDoc(doc(me(), 'users/alice'), { ...profile, name: 'x'.repeat(40) }));
});

test('friend codes cannot be stolen', async () => {
  await assertSucceeds(setDoc(doc(me(), 'codes/ABC234'), { uid: 'alice' }));
  await assertFails(setDoc(doc(other(), 'codes/ABC234'), { uid: 'bob' }));          // taken
  await assertFails(setDoc(doc(other(), 'codes/XYZ234'), { uid: 'alice' }));        // someone else's uid
  await assertFails(setDoc(doc(me(), 'codes/TOOLONG1'), { uid: 'alice' }));
  await assertSucceeds(getDoc(doc(other(), 'codes/ABC234')));
});

test('inbox: only the sender writes their own entry, only the owner reads/clears', async () => {
  await assertSucceeds(setDoc(doc(other(), 'users/alice/incoming/bob'), { removed: false }));
  await assertFails(setDoc(doc(other(), 'users/alice/incoming/carol'), { removed: false })); // impersonation
  await assertFails(getDoc(doc(other(), 'users/alice/incoming/bob')));
  await assertSucceeds(getDoc(doc(me(), 'users/alice/incoming/bob')));
  await assertSucceeds(deleteDoc(doc(me(), 'users/alice/incoming/bob')));
  await assertFails(setDoc(doc(other(), 'users/alice/incoming/bob'), { removed: 'yes' }));
});

test('verified ticks and gym can be published, within limits', async () => {
  const gym = { level: 1, wall: 2, floor: 0, items: ['bench,0,1', 'wingsuit'] };
  await assertSucceeds(setDoc(doc(me(), 'users/alice'), { ...profile, verified: { '2026-12-04': ['SLEEP'] }, gym }));
  await assertSucceeds(setDoc(doc(me(), 'users/alice'), { ...profile, gym: null }));
  await assertFails(setDoc(doc(me(), 'users/alice'), { ...profile, gym: { ...gym, items: Array(81).fill('dumbbell') } }));
});

test('pokes: signed with own uid, only the owner reads/clears', async () => {
  await assertSucceeds(addDoc(collection(other(), 'users/alice/pokes'), { from: 'bob', emoji: '👉' }));
  await assertFails(addDoc(collection(other(), 'users/alice/pokes'), { from: 'carol', emoji: '👉' }));   // impersonation
  await assertFails(addDoc(collection(other(), 'users/alice/pokes'), { from: 'bob', emoji: 'x'.repeat(30) }));
  await assertFails(addDoc(collection(other(), 'users/alice/pokes'), { from: 'bob', emoji: '👉', spam: 1 }));
  await assertFails(addDoc(collection(anon(), 'users/alice/pokes'), { from: 'bob', emoji: '👉' }));
  await assertFails(getDocs(collection(other(), 'users/alice/pokes')));
  const snap = await assertSucceeds(getDocs(collection(me(), 'users/alice/pokes')));
  await assertSucceeds(deleteDoc(snap.docs[0].ref));
});

test('gym visitors: only as yourself, with server time; only the owner sees them', async () => {
  const v = { name: 'Bob', look: { skin: 2 }, at: serverTimestamp() };
  await assertSucceeds(setDoc(doc(other(), 'users/alice/visitors/bob'), v));
  await assertSucceeds(setDoc(doc(other(), 'users/alice/visitors/bob'), v)); // heartbeat
  await assertFails(setDoc(doc(other(), 'users/alice/visitors/carol'), v)); // impersonation
  await assertFails(setDoc(doc(other(), 'users/alice/visitors/bob'), { ...v, at: new Date(2020, 1, 1) })); // fake time
  await assertFails(setDoc(doc(other(), 'users/alice/visitors/bob'), { ...v, extra: 1 }));
  await assertFails(setDoc(doc(me(), 'users/alice/visitors/alice'), { ...v, name: 'Alice' })); // own gym
  await assertFails(getDocs(collection(other(), 'users/alice/visitors')));
  await assertSucceeds(getDocs(collection(me(), 'users/alice/visitors')));
  await assertSucceeds(deleteDoc(doc(me(), 'users/alice/visitors/bob'))); // owner clears stale presence
  await assertSucceeds(setDoc(doc(other(), 'users/alice/visitors/bob'), v));
  await assertSucceeds(deleteDoc(doc(other(), 'users/alice/visitors/bob'))); // visitor leaves
});
