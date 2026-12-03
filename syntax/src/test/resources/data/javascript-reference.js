// Un commentaire de fin de ligne — la démonstration du lexeur JavaScript.
import { Panier, SEUIL } from "./panier.mjs";

const MOTIF = /^[a-z]+[-_]\d{2,}$/gi;
let a = 4, b = 2, c;
const AUTRE = a / b / c;
const ENCORE = MOTIF.test("ab-42") ? a / 2 : /\s+/g.source.length;

export class Panier extends Base {
  #prive = 0;

  constructor(nom = "défaut", ...reste) {
    super(...reste);
    this.nom = nom;
    this.cache = new Map();
  }

  async charge(ligne) {
    if (!ligne || ligne.length > SEUIL) {
      throw new Error(`la ligne ${ligne} dépasse le seuil ${SEUIL}`);
    }
    const cle = ligne.replace(/[A-Z]/g, m => m.toLowerCase());
    this.cache.set(cle, `${cle}-${this.cache.size + 1}`);
    return true;
  }

  gabarit(nom) {
    const modele = `Bonjour ${nom.toUpperCase()},
tu as ${this.cache.size} entrée(s) : ${[...this.cache.keys()].join(", ")}
et ${`encore ${nom}`}`;
    let total = 0n;
    for (const x of [1, 2, 3]) total += x ** 2;
    return modele ?? total;
  }
}

/* Un commentaire
   de bloc. */
function division(a, b) {
  return a / b;
}
