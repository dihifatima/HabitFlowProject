// Service worker FCM pour le web.
// Remplace l'ancien contenu (extrait du SDK Firebase avec "import", invalide dans un service worker classique :
// l'enregistrement échouait, donc getToken() échouait aussi sur le web).
importScripts("https://www.gstatic.com/firebasejs/10.12.2/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/10.12.2/firebase-messaging-compat.js");

firebase.initializeApp({
  apiKey: "AIzaSyDTaWM9tixw1u1xo072_rBYWWBElE-W7iA",
  authDomain: "habitflow-33219.firebaseapp.com",
  projectId: "habitflow-33219",
  storageBucket: "habitflow-33219.firebasestorage.app",
  messagingSenderId: "1026167030712",
  appId: "1:1026167030712:web:b075c007a49632889d854d",
});

// L'initialisation de messaging suffit : quand l'onglet n'est pas au premier plan, le SDK affiche
// automatiquement les messages qui contiennent un titre et un contenu (notre cas).
firebase.messaging();
