const fs = require("node:fs");
const vm = require("node:vm");
const colecoes = {};
const database = new Proxy({
  getCollectionInfos: () => [],
  createCollection(nome, options) { colecoes[nome] = { options, indices: [] }; },
}, {
  get(alvo, chave) {
    return chave in alvo ? alvo[chave] : {
      createIndex(key, options) { colecoes[chave].indices.push({ key, ...options }); },
    };
  },
});
vm.runInNewContext(fs.readFileSync("sql/init_collections.js", "utf8"), {
  db: { getSiblingDB: () => database }, print() {},
});
console.log(JSON.stringify(colecoes));
