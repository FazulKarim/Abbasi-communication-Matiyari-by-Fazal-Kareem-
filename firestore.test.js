const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_shop_owner";
const BOB_UID = "bob_other_user";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPhonePayload(uid, ts) {
  return {
    userId: uid,
    purchaseId: "pur_1",
    purchaseInvoiceNo: "PUR-0001",
    saleId: "",
    saleInvoiceNo: "",
    category: "NEW",
    status: "IN_STOCK",
    brand: "Samsung",
    model: "Galaxy A15",
    ram: "8GB",
    rom: "256GB",
    color: "Blue",
    ptaStatus: "PTA Approved",
    warranty: "1 Year Official",
    imei1: "351234567890123",
    imei2: "351234567890124",
    serialNumber: "R58W123456",
    conditionRating: "",
    batteryHealth: "",
    hasBox: true,
    tags: ["PTA Approved"],
    photoFiles: [],
    purchasePrice: 52000,
    expectedSalePrice: 56000,
    soldPrice: 0,
    supplierName: "Karachi Mobile Hub",
    supplierPhone: "03001234567",
    purchaseDateMillis: Date.now() - 86400000,
    deletedAtMillis: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPurchasePayload(uid, ts) {
  return {
    userId: uid,
    invoiceNo: "PUR-0001",
    category: "NEW",
    partyName: "Karachi Mobile Hub",
    partyPhone: "03001234567",
    dealerBillNo: "DB-991",
    sellerCnic: "",
    sellerAddress: "",
    cnicFrontFile: "",
    cnicBackFile: "",
    sellerPhotoFile: "",
    phoneIds: ["phone_1"],
    totalQuantity: 1,
    grandTotal: 52000,
    status: "ACTIVE",
    purchaseDateMillis: Date.now() - 86400000,
    deletedAtMillis: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSalePayload(uid, ts) {
  return {
    userId: uid,
    invoiceNo: "SAL-0001",
    customerName: "Imran Ali",
    customerPhone: "03121234567",
    promiseDate: "2026-12-10",
    handoverPhotoFile: "",
    phoneIds: ["phone_1"],
    soldItems: [
      {
        phoneId: "phone_1",
        brand: "Samsung",
        model: "Galaxy A15",
        ram: "8GB",
        rom: "256GB",
        color: "Blue",
        imei1: "351234567890123",
        imei2: "351234567890124",
        serialNumber: "R58W123456",
        category: "NEW",
        ptaStatus: "PTA Approved",
        conditionRating: "",
        purchasePrice: 52000,
        salePrice: 56000,
      },
    ],
    subtotal: 56000,
    discount: 1000,
    netTotal: 55000,
    totalPurchaseCost: 52000,
    netProfit: 3000,
    cashPaid: 40000,
    jazzCashPaid: 5000,
    easypaisaPaid: 0,
    bankTransferPaid: 0,
    initialReceived: 45000,
    totalReceived: 45000,
    remainingUdhar: 10000,
    paymentStatus: "UDHAR",
    status: "ACTIVE",
    saleDateMillis: Date.now() - 10000,
    deletedAtMillis: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPaymentPayload(uid, ts) {
  return {
    userId: uid,
    receiptNo: "PAY-0001",
    saleId: "sale_1",
    saleInvoiceNo: "SAL-0001",
    customerName: "Imran Ali",
    customerPhone: "03121234567",
    cashAmount: 5000,
    jazzCashAmount: 5000,
    easypaisaAmount: 0,
    bankTransferAmount: 0,
    totalAmount: 10000,
    note: "Final settlement",
    status: "ACTIVE",
    paymentDateMillis: Date.now() - 5000,
    deletedAtMillis: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validShopProfilePayload(uid, ts) {
  return {
    userId: uid,
    shopName: "ABBASI COMMUNICATION MATIYARI",
    tagline: "By Fazal Kareem",
    address: "Shop No. 5, Imam Bargah Street, Press Club, Main Bus Stop, Matiyari",
    phone: "03001112233",
    logoFileName: "",
    pinCode: "",
    pinEnabled: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any shop collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 5000);
  await assertFails(db.collection(`users/${ALICE_UID}/phones`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/purchases`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/sales`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/payments`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/shop_profile/main`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/phones/phone_1`).set(validPhonePayload(ALICE_UID, ts)));
});

test("Cross-user access is strictly blocked on all collections", async () => {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${ALICE_UID}/phones/phone_1`).set(validPhonePayload(ALICE_UID, ts));
    await adminDb.doc(`users/${ALICE_UID}/sales/sale_1`).set(validSalePayload(ALICE_UID, ts));
    await adminDb.doc(`users/${ALICE_UID}/shop_profile/main`).set(validShopProfilePayload(ALICE_UID, ts));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/phones`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/phones/phone_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/sales/sale_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/shop_profile/main`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/phones/phone_1`).update({
      brand: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/phones/phone_1`).delete());
});

test("Authenticated owner CRUD works across shop_profile, phones, purchases, sales, and payments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  // Shop Profile
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/shop_profile/main`).set(validShopProfilePayload(ALICE_UID, ts)));
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/shop_profile/main`).update({
      phone: "03009998877",
      pinCode: "1234",
      pinEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Phone Unit create, list, sale update, soft-delete, restore
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/phones/phone_1`).set(validPhonePayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/phones`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/phones/phone_1`).update({
      status: "SOLD",
      saleId: "sale_1",
      saleInvoiceNo: "SAL-0001",
      soldPrice: 56000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/phones/phone_1`).update({
      status: "DELETED",
      deletedAtMillis: Date.now() - 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Purchase Invoice
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/purchases/pur_1`).set(validPurchasePayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/purchases`).get());

  // Sale Invoice create + payment sync update
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sales/sale_1`).set(validSalePayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/sales`).get());
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sales/sale_1`).update({
      totalReceived: 55000,
      remainingUdhar: 0,
      paymentStatus: "PAID",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Udhar Payment
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/payments/pay_1`).set(validPaymentPayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/payments`).get());
});

test("Shadow updates, ghost fields, immutable createdAt mutation, invalid discount, and future timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/phones/phone_1`).set(validPhonePayload(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/sales/sale_1`).set(validSalePayload(ALICE_UID, ts)));

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/phones/phone_2`).set({
      ...validPhonePayload(ALICE_UID, ts),
      id: "phone_2",
    })
  );

  // Reject ghost field on update
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/phones/phone_1`).update({
      ghostField: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/phones/phone_1`).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/phones/phone_3`).set(
      validPhonePayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject discount exceeding subtotal
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/sales/sale_bad`).set({
      ...validSalePayload(ALICE_UID, ts),
      subtotal: 50000,
      discount: 60000,
    })
  );
});
