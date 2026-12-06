// EL VITA Web PWA — Synchronisation Firebase Firestore & Google Sign-In
// Ne collecte et ne transmet JAMAIS de données cliniques, patients, observations ou analyses.

const FIREBASE_CONFIG = {
  apiKey: "AIzaSyDcfrpk8G8mE3mJAnoXS5GR-SW_N4Nf-04",
  authDomain: "gen-lang-client-0242119644.firebaseapp.com",
  projectId: "gen-lang-client-0242119644",
  storageBucket: "gen-lang-client-0242119644.firebasestorage.app",
  messagingSenderId: "742995761566",
  appId: "1:742995761566:android:d1ef17eff8baf6b7169e8f"
};

const FIRESTORE_DATABASE_ID = "ai-studio-android-elvita-fd3d5892-9443-4a33-acd7-2b868bfcd26d";
const COLLECTION_TELEMETRY = "telemetry_installs";

let sdk = null;
let fbApp = null;
let fbAuth = null;
let fbDb = null;
let initPromise = null;
let currentUser = null;

function todayIso() {
  const d = new Date();
  const pad = n => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function shiftIso(days) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  const pad = n => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function formatFrenchShort(isoDay) {
  if (!isoDay || !/^\d{4}-\d{2}-\d{2}$/.test(isoDay)) return isoDay || "—";
  const parts = isoDay.split("-");
  return `${parts[2]}/${parts[1]}`;
}

async function ensureInitialized() {
  if (fbDb && fbAuth) return true;
  if (initPromise) return initPromise;

  initPromise = (async () => {
    try {
      const [appMod, authMod, fsMod] = await Promise.all([
        import("https://www.gstatic.com/firebasejs/11.6.1/firebase-app.js"),
        import("https://www.gstatic.com/firebasejs/11.6.1/firebase-auth.js"),
        import("https://www.gstatic.com/firebasejs/11.6.1/firebase-firestore.js")
      ]);
      sdk = { appMod, authMod, fsMod };
      fbApp = appMod.getApps().length ? appMod.getApp() : appMod.initializeApp(FIREBASE_CONFIG);
      fbAuth = authMod.getAuth(fbApp);
      fbDb = fsMod.getFirestore(fbApp, FIRESTORE_DATABASE_ID);

      authMod.onAuthStateChanged(fbAuth, async (user) => {
        currentUser = user;
        if (typeof window.onElVitaFirebaseAuthChange === "function") {
          window.onElVitaFirebaseAuthChange(user ? { uid: user.uid, email: user.email || "" } : null);
        }
        if (user) {
          const uuid = typeof window.getOrCreateAnonymousWebInstallUuid === "function"
            ? window.getOrCreateAnonymousWebInstallUuid()
            : null;
          if (uuid) {
            await syncWebHeartbeat(uuid);
          }
        }
      });
      return true;
    } catch (_err) {
      initPromise = null;
      return false;
    }
  })();

  return initPromise;
}

async function signInWithGoogle() {
  const ok = await ensureInitialized();
  if (!ok || !sdk || !fbAuth) {
    throw new Error("Connexion Internet requise pour charger le service Google.");
  }
  try {
    const provider = new sdk.authMod.GoogleAuthProvider();
    const res = await sdk.authMod.signInWithPopup(fbAuth, provider);
    currentUser = res.user;
    return res.user;
  } catch (err) {
    if (err && err.code === "auth/unauthorized-domain") {
      throw new Error(
        `Domaine (${window.location.hostname}) non encore autorisé dans Firebase Console → Authentication → Settings → Authorized domains.`
      );
    }
    throw err;
  }
}

async function signOutGoogleWeb() {
  const ok = await ensureInitialized();
  if (ok && sdk && fbAuth) {
    await sdk.authMod.signOut(fbAuth);
  }
  currentUser = null;
}

async function syncWebHeartbeat(installUuid, appVersion = "1.0.0") {
  const ok = await ensureInitialized();
  if (!ok || !sdk || !fbDb || !currentUser) return false;
  const uid = currentUser.uid;
  const today = todayIso();
  const docRef = sdk.fsMod.doc(fbDb, COLLECTION_TELEMETRY, uid);
  try {
    const snap = await sdk.fsMod.getDoc(docRef);
    if (!snap.exists()) {
      await sdk.fsMod.setDoc(docRef, {
        userId: uid,
        installUuid: installUuid,
        platform: "WEB_IOS",
        plan: "FREE",
        subscriptionStatus: "ACTIVE",
        firstSeenDay: today,
        lastActiveDay: today,
        appVersion: appVersion,
        createdAt: sdk.fsMod.serverTimestamp(),
        updatedAt: sdk.fsMod.serverTimestamp()
      });
    } else {
      await sdk.fsMod.updateDoc(docRef, {
        platform: "WEB_IOS",
        lastActiveDay: today,
        appVersion: appVersion,
        updatedAt: sdk.fsMod.serverTimestamp()
      });
    }
    return true;
  } catch (_e) {
    return false;
  }
}

async function fetchAdminSnapshot(period, customStart, customEnd) {
  const ok = await ensureInitialized();
  if (!ok || !sdk || !fbDb) {
    return {
      active: false,
      message: "Service Firebase hors ligne ou indisponible pour le moment."
    };
  }
  if (!currentUser) {
    return {
      active: false,
      message: "Connectez votre compte Google administrateur ci-dessous pour activer la synchronisation Firebase."
    };
  }

  try {
    const uuid = typeof window.getOrCreateAnonymousWebInstallUuid === "function"
      ? window.getOrCreateAnonymousWebInstallUuid()
      : "web-anon";
    await syncWebHeartbeat(uuid);

    const q = sdk.fsMod.query(sdk.fsMod.collection(fbDb, COLLECTION_TELEMETRY), sdk.fsMod.limit(1000));
    const snap = await sdk.fsMod.getDocs(q);
    const records = snap.docs.map(d => ({ id: d.id, ...d.data() }));

    const today = todayIso();
    const weekStart = shiftIso(-6);
    const monthStart = shiftIso(-29);

    let rangeStart = weekStart;
    let rangeEnd = today;
    if (period === "Aujourd'hui") {
      rangeStart = today;
      rangeEnd = today;
    } else if (period === "30 jours") {
      rangeStart = monthStart;
      rangeEnd = today;
    } else if (period === "Personnalisée") {
      rangeStart = customStart || monthStart;
      rangeEnd = customEnd || today;
      if (rangeStart > rangeEnd) [rangeStart, rangeEnd] = [rangeEnd, rangeStart];
    }

    const uniqueUuids = new Set(records.map(r => r.installUuid).filter(Boolean));
    const activeInPeriod = records.filter(r => r.lastActiveDay >= rangeStart && r.lastActiveDay <= rangeEnd);
    const newInPeriod = records.filter(r => r.firstSeenDay >= rangeStart && r.firstSeenDay <= rangeEnd);

    const rows = records
      .filter(r => (r.lastActiveDay >= rangeStart && r.lastActiveDay <= rangeEnd) || (r.firstSeenDay >= rangeStart && r.firstSeenDay <= rangeEnd))
      .sort((a, b) => (b.lastActiveDay || "").localeCompare(a.lastActiveDay || ""))
      .slice(0, 50)
      .map(r => ({
        id: String(r.userId || r.id || "").slice(0, 8),
        plan: r.plan === "PRO_PLUS" ? "PRO PLUS" : (r.plan === "PRO" ? "PRO" : "Gratuit"),
        start: formatFrenchShort(r.firstSeenDay),
        exp: r.plan === "FREE" ? "—" : "Serveur",
        status: r.subscriptionStatus === "EXPIRED" ? "Expiré" : (r.subscriptionStatus === "CANCELLED" ? "Annulé" : "Actif")
      }));

    return {
      active: true,
      message: `Synchronisation Firebase active — ${records.length} enregistrement(s) anonymes synchronisés.`,
      general: {
        installations: uniqueUuids.size,
        registered: records.length,
        activePeriod: activeInPeriod.length,
        newUsers: newInPeriod.length,
        activeToday: records.filter(r => r.lastActiveDay === today).length,
        activeWeek: records.filter(r => r.lastActiveDay >= weekStart && r.lastActiveDay <= today).length,
        activeMonth: records.filter(r => r.lastActiveDay >= monthStart && r.lastActiveDay <= today).length
      },
      subs: {
        pro: records.filter(r => r.plan === "PRO").length,
        proPlus: records.filter(r => r.plan === "PRO_PLUS").length,
        activeSubs: records.filter(r => r.plan !== "FREE" && r.subscriptionStatus === "ACTIVE").length,
        freeUsers: records.filter(r => r.plan === "FREE").length,
        expired: records.filter(r => r.subscriptionStatus === "EXPIRED").length,
        cancelled: records.filter(r => r.subscriptionStatus === "CANCELLED").length
      },
      rows
    };
  } catch (err) {
    const code = err && err.code ? err.code : "";
    if (code === "permission-denied") {
      return {
        active: false,
        message: `Accès réservé au compte Google administrateur autorisé (${currentUser.email || "non vérifié"}).`
      };
    }
    return {
      active: false,
      message: `Synchronisation Firebase indisponible (${err && err.message ? err.message : "erreur réseau"}).`
    };
  }
}

window.ElVitaFirebaseSync = {
  init: ensureInitialized,
  signInWithGoogle,
  signOut: signOutGoogleWeb,
  syncWebHeartbeat,
  fetchAdminSnapshot,
  getCurrentUser: () => currentUser ? { uid: currentUser.uid, email: currentUser.email || "" } : null
};

ensureInitialized();
