package fr.tilleuls.mediatheque.penalite;

import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Emprunt;
import fr.tilleuls.mediatheque.model.TypeDocument;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CalculateurPenalitesTest {

    private static final LocalDate RETOUR_PREVU = LocalDate.of(2026, 3, 10);

    private final GrilleTarifaire grille = new GrilleTarifaire(
            Map.of(TypeDocument.LIVRE, new BigDecimal("0.20"),
                   TypeDocument.BD, new BigDecimal("0.20"),
                   TypeDocument.DVD, new BigDecimal("0.50")),
            new BigDecimal("5.00"),
            3);

    private final CalculateurPenalites calculateur = new CalculateurPenalites(grille);

    private final Adherent adulte = new Adherent("A-0042", "Jeanne Martin", Categorie.ADULTE);

    private Emprunt empruntDe(TypeDocument type) {
        Document document = new Document("D-0001", "Un document", type);
        return new Emprunt(adulte, document, RETOUR_PREVU.minusDays(type.dureeEmpruntJours()), RETOUR_PREVU);
    }

    @Test
    void pas_de_penalite_si_le_document_est_rendu_a_temps() {
        assertEquals(new BigDecimal("0.00"), calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU));
    }

    @Test
    void pas_de_penalite_si_le_document_est_rendu_en_avance() {
        assertEquals(new BigDecimal("0.00"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.minusDays(4)));
    }

    @Test
    void cinq_jours_de_retard_de_livre_coutent_quarante_centimes() {
        assertEquals(new BigDecimal("0.40"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(5)));
    }

    @Test
    void un_enfant_ne_paie_jamais_de_penalite() {
        Adherent enfant = new Adherent("E-0007", "Léo Martin", Categorie.ENFANT);
        Document livre = new Document("L-0001", "Le Petit Prince", TypeDocument.LIVRE);
        Emprunt emprunt = new Emprunt(enfant, livre, RETOUR_PREVU.minusDays(21), RETOUR_PREVU);

        assertEquals(new BigDecimal("0.00"), calculateur.calculer(emprunt, RETOUR_PREVU.plusDays(20)));
    }

    @Test
    void la_penalite_est_plafonnee() {
        assertEquals(new BigDecimal("5.00"),
                calculateur.calculer(empruntDe(TypeDocument.DVD), RETOUR_PREVU.plusDays(60)));
    }

    @Test
    void compte_les_jours_ecoules_depuis_la_date_prevue() {
        Emprunt emprunt = empruntDe(TypeDocument.LIVRE);

        assertAll(
                () -> assertEquals(0, CalculateurPenalites.joursDeRetard(emprunt, RETOUR_PREVU)),
                () -> assertEquals(1, CalculateurPenalites.joursDeRetard(emprunt, RETOUR_PREVU.plusDays(1))),
                () -> assertEquals(-4, CalculateurPenalites.joursDeRetard(emprunt, RETOUR_PREVU.minusDays(4))));
    }

    @Test
    void applique_exactement_le_tarif_du_type_document_apres_tolerance() {
        assertEquals(new BigDecimal("0.80"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(7)));
        assertEquals(new BigDecimal("1.00"),
                calculateur.calculer(empruntDe(TypeDocument.DVD), RETOUR_PREVU.plusDays(5)));
        assertEquals(new BigDecimal("0.40"),
                calculateur.calculer(empruntDe(TypeDocument.BD), RETOUR_PREVU.plusDays(5)));
    }

    @Test
    void la_tolerance_enleve_les_jours_autorises() {
        assertAll(
                () -> assertEquals(new BigDecimal("0.00"),
                        calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(3))),
                () -> assertEquals(new BigDecimal("0.20"),
                        calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(4))));
    }

    @Test
    void mme_martine_lefevre_ne_paie_pas_pour_trois_jours_de_retard() {
        LocalDate retourPrevu = LocalDate.of(2026, 10, 13);
        Adherent martineLefevre = new Adherent("A-1187", "Mme Martine Lefèvre", Categorie.ADULTE);
        Document petitPrince = new Document("L-PRINCE", "Le Petit Prince", TypeDocument.LIVRE);
        Emprunt emprunt = new Emprunt(
                martineLefevre,
                petitPrince,
                retourPrevu.minusDays(TypeDocument.LIVRE.dureeEmpruntJours()),
                retourPrevu);

        assertEquals(new BigDecimal("0.00"),
                calculateur.calculer(emprunt, LocalDate.of(2026, 10, 16)));
    }

    @Test
    void arrondit_le_montant_a_deux_decimales_en_demi_unite_superieure() {
        GrilleTarifaire grilleArrondie = new GrilleTarifaire(
                Map.of(TypeDocument.LIVRE, new BigDecimal("0.335")),
                new BigDecimal("5.00"),
                2);
        CalculateurPenalites calculateurArrondi = new CalculateurPenalites(grilleArrondie);

        assertEquals(new BigDecimal("0.34"),
                calculateurArrondi.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(3)));
    }
}
