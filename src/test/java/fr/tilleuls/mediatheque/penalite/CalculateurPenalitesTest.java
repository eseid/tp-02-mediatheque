package fr.tilleuls.mediatheque.penalite;

import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Emprunt;
import fr.tilleuls.mediatheque.model.TypeDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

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

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void aucun_facture_dans_la_tolerance(int joursDeRetard) {
        assertEquals(new BigDecimal("0.00"),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(joursDeRetard)));
    }

    @ParameterizedTest
    @CsvSource({
            "4, 0.20",
            "5, 0.40",
            "6, 0.60"
    })
    void seuls_les_jours_apres_la_tolerance_sont_factures(int joursDeRetard, String montantAttendu) {
        assertEquals(new BigDecimal(montantAttendu),
                calculateur.calculer(empruntDe(TypeDocument.LIVRE), RETOUR_PREVU.plusDays(joursDeRetard)));
    }

    @ParameterizedTest
    @CsvSource({
            "LIVRE, 0.20",
            "BD, 0.20",
            "DVD, 0.50"
    })
    void applique_le_tarif_journalier_de_chaque_type(String typeNom, String montantAttendu) {
        TypeDocument type = TypeDocument.valueOf(typeNom);

        assertEquals(new BigDecimal(montantAttendu),
                calculateur.calculer(empruntDe(type), RETOUR_PREVU.plusDays(4)));
    }

    @Test
    void un_etudiant_paie_les_memes_penalites_qu_un_adulte() {
        Adherent etudiant = new Adherent("E-0008", "Luc Martin", Categorie.ETUDIANT);
        Document livre = new Document("L-0001", "Le Petit Prince", TypeDocument.LIVRE);
        Emprunt emprunt = new Emprunt(etudiant, livre, RETOUR_PREVU.minusDays(21), RETOUR_PREVU);

        assertEquals(new BigDecimal("0.40"), calculateur.calculer(emprunt, RETOUR_PREVU.plusDays(5)));
    }

    @Test
    void un_enfant_ne_paie_jamais_de_penalite() {
        Adherent enfant = new Adherent("E-0007", "Léo Martin", Categorie.ENFANT);

        for (TypeDocument type : TypeDocument.values()) {
            Document document = new Document("D-0001", "Un document", type);
            Emprunt emprunt = new Emprunt(enfant, document, RETOUR_PREVU.minusDays(type.dureeEmpruntJours()), RETOUR_PREVU);

            assertEquals(new BigDecimal("0.00"),
                    calculateur.calculer(emprunt, RETOUR_PREVU.plusDays(60)));
        }
    }

    @Test
    void la_penalite_est_plafonnee() {
        assertEquals(new BigDecimal("5.00"),
                calculateur.calculer(empruntDe(TypeDocument.DVD), RETOUR_PREVU.plusDays(60)));
    }

    @Test
    void a_la_tolerance_exacte_aucun_tarif_n_est_consulte() {
        GrilleTarifaire grilleSansDVD = new GrilleTarifaire(
                Map.of(TypeDocument.LIVRE, new BigDecimal("0.20")),
                new BigDecimal("5.00"),
                3);
        CalculateurPenalites calculateurSansDVD = new CalculateurPenalites(grilleSansDVD);

        assertEquals(new BigDecimal("0.00"),
                calculateurSansDVD.calculer(empruntDe(TypeDocument.DVD), RETOUR_PREVU.plusDays(3)));
    }
}
