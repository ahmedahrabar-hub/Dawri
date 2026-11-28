const { createECDH } = require('node:crypto');

const paire = createECDH('prime256v1');
paire.generateKeys();
const scalaire = paire.getPrivateKey();
const clePrivee = Buffer.alloc(32);
scalaire.copy(clePrivee, clePrivee.length - scalaire.length);

process.stdout.write(JSON.stringify({
  publicKey: paire.getPublicKey().toString('base64url'),
  privateKey: clePrivee.toString('base64url')
}));
