// La référence TypeScript : les mots propres du langage, les gabarits,
// les regex et les types s'y lisent.
declare namespace Comptes {
    interface Entree {
        readonly id: number;
        nom: string;
        etiquettes?: string[];
    }

    enum Etat {
        Ouvert,
        Ferme,
        EnAttente,
    }
}

abstract class Registre<T extends object> implements Iterable<T> {
    protected entrees: Map<string, T> = new Map();

    abstract filtre(entree: T): boolean;

    public ajoute(cle: string, entree: T): void {
        this.entrees.set(cle, entree);
    }

    compte(cle: keyof typeof Comptes.Entree): number {
        const motif = /[\s,]+/g;
        const gabarit = `registre : ${cle} (${this.entrees.size})`;
        return gabarit.split(motif).length;
    }
}

function lit<T>(valeur: T | null): T {
    return valeur as T;
}

const etat = Comptes.Etat.EnAttente satisfies number;
