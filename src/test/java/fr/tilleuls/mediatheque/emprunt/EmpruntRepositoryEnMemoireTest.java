package fr.tilleuls.mediatheque.emprunt;

import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Emprunt;
import fr.tilleuls.mediatheque.model.TypeDocument;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class EmpruntRepositoryEnMemoireTest {

    @Test
    void nombreEmpruntsEnCours_ne_compte_que_les_emprunts_de_l_adherent_demande() {
        EmpruntRepositoryEnMemoire repository = new EmpruntRepositoryEnMemoire();
        Adherent jeanne = new Adherent("A-0042", "Jeanne Martin", Categorie.ADULTE);
        Adherent paul = new Adherent("A-0051", "Paul Durand", Categorie.ADULTE);
        Document livre1 = new Document("L-0001", "Le Petit Prince", TypeDocument.LIVRE);
        Document livre2 = new Document("L-0002", "Dune", TypeDocument.LIVRE);

        repository.enregistrer(new Emprunt(jeanne, livre1, LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 23)));
        repository.enregistrer(new Emprunt(paul, livre2, LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 23)));

        assertEquals(1, repository.nombreEmpruntsEnCours("A-0042"));
        assertEquals(0, repository.nombreEmpruntsEnCours("A-9999"));
    }
}