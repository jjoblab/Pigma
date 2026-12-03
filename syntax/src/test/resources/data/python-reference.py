# Un commentaire de fin de ligne — la démonstration du lexeur Python.
import re
from collections import OrderedDict as Ordre

@decorateur(arg=1)
class Panier(OrderedDict):
    """La docstring triple — elle traverse les lignes."""

    SEUIL: int = 0b1010_1100
    AUTRE = 0xFF | 0o777 | 1_000_000
    POIDS = 3.14e-10
    COMPLEXE = 2j

    def __init__(self, nom, *args, **kwargs):
        self.nom = nom
        self._cache = {}
        self.total = 0

    async def charge(self, ligne: str) -> bool:
        if (n := len(ligne)) > self.SEUIL and ligne not in self._cache:
            self._cache[ligne] = ligne.upper()
            return True
        elif not ligne:
            raise ValueError(f'la ligne {ligne!r} est vide')
        return False

    def gabarit(self, cle: str) -> str:
        # le f-gabarit ouvre une expression, l'expression se lexe comme du code
        return f"la {cle} vaut {self._cache.get(cle, 0):>{len(cle) + 2}}."

    def brut(self):
        motif = re.compile(r"\d+\.\d*")
        octets = b"brut\x00"
        simple = 'guillemet simple " dedans'
        triple_s = '''apostrophes
sur deux lignes'''
        return f'''{motif.pattern} et {octets!r}'''

    def boucle(self):
        for i, (cle, valeur) in enumerate(self.items()):
            while i < 10:
                i += 1
                yield i ** 2 // 3 % 4
