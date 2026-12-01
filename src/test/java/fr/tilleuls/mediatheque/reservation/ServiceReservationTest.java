package fr.tilleuls.mediatheque.reservation;

import fr.tilleuls.mediatheque.emprunt.EmpruntRepository;
import fr.tilleuls.mediatheque.emprunt.EmpruntRepositoryEnMemoire;
import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Reservation;
import fr.tilleuls.mediatheque.model.StatutReservation;
import fr.tilleuls.mediatheque.model.TypeDocument;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceReservationTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final LocalDate MERCREDI_25_NOV = LocalDate.of(2026, 11, 25);

    private final ReservationRepository reservationRepository = new ReservationRepositoryEnMemoire();
    private final EmpruntRepository empruntRepository = new EmpruntRepositoryEnMemoire();
    private final ServiceReservation service = new ServiceReservation(
            reservationRepository, empruntRepository, horlogeAu(MERCREDI_25_NOV));

    private final Adherent adulte = new Adherent("A-0042", "Jeanne Martin", Categorie.ADULTE);
    private final Document livre = new Document("L-0001", "Les Misérables", TypeDocument.LIVRE);

    // US 1

    @Test
    void reserve_un_document_actuellement_emprunte() {
        emprunterLeLivrePour(adulte);

        Reservation reservation = service.reserver(adulte, livre);

        assertEquals(adulte, reservation.adherent());
        assertEquals(livre, reservation.document());
        assertEquals(MERCREDI_25_NOV, reservation.dateReservation());
        assertEquals(StatutReservation.EN_ATTENTE, reservation.statut());
    }

    @Test
    void refuse_de_reserver_un_document_disponible_en_rayon() {
        ReservationRefuseeException erreur = assertThrows(
                ReservationRefuseeException.class,
                () -> service.reserver(adulte, livre));

        assertTrue(erreur.getMessage().contains("n'est pas emprunté"));
    }

    @Test
    void refuse_une_deuxieme_reservation_en_cours_du_meme_document() {
        emprunterLeLivrePour(adulte);
        service.reserver(adulte, livre);

        ReservationRefuseeException erreur = assertThrows(
                ReservationRefuseeException.class,
                () -> service.reserver(adulte, livre));

        assertTrue(erreur.getMessage().contains("réserve déjà"));
    }

    @Test
    void un_adulte_peut_avoir_trois_reservations_en_cours() {
        emprunterLeLivrePour(adulte);
        service.reserver(adulte, livre);

        for (int i = 2; i <= 3; i++) {
            Document autreLivre = livre("L-000" + i);
            emprunterLeLivrePour(adulte, autreLivre);
            service.reserver(adulte, autreLivre);
        }

        Document quartoLivre = livre("L-0004");
        emprunterLeLivrePour(adulte, quartoLivre);

        ReservationRefuseeException erreur = assertThrows(
                ReservationRefuseeException.class,
                () -> service.reserver(adulte, quartoLivre));

        assertTrue(erreur.getMessage().contains("3 réservations maximum"));
    }

    @Test
    void un_etudiant_peut_avoir_trois_reservations_en_cours() {
        Adherent etudiant = new Adherent("S-0310", "Nadia Benali", Categorie.ETUDIANT);

        for (int i = 1; i <= 3; i++) {
            Document autreLivre = livre("L-010" + i);
            emprunterLeLivrePour(etudiant, autreLivre);
            service.reserver(etudiant, autreLivre);
        }

        Document quartoLivre = livre("L-0104");
        emprunterLeLivrePour(etudiant, quartoLivre);

        ReservationRefuseeException erreur = assertThrows(
                ReservationRefuseeException.class,
                () -> service.reserver(etudiant, quartoLivre));

        assertTrue(erreur.getMessage().contains("3 réservations maximum"));
    }

    @Test
    void un_enfant_ne_peut_avoir_qu_une_reservation_en_cours() {
        Adherent enfant = new Adherent("E-0007", "Léo Martin", Categorie.ENFANT);
        emprunterLeLivrePour(enfant);
        service.reserver(enfant, livre);

        Document autreLivre = livre("L-0201");
        emprunterLeLivrePour(enfant, autreLivre);

        ReservationRefuseeException erreur = assertThrows(
                ReservationRefuseeException.class,
                () -> service.reserver(enfant, autreLivre));

        assertTrue(erreur.getMessage().contains("1 réservation maximum"));
    }

    @Test
    void les_reservations_d_un_document_sont_servies_dans_l_ordre() {
        emprunterLeLivrePour(adulte);
        Adherent petit = new Adherent("A-0051", "M. Petit", Categorie.ADULTE);
        Adherent leroy = new Adherent("A-0062", "Mme Leroy", Categorie.ADULTE);

        service.reserver(petit, livre);
        service.reserver(adulte, livre);
        service.reserver(leroy, livre);

        List<Reservation> reservations = reservationRepository.duDocument(livre.code());
        assertEquals(List.of(petit, adulte, leroy), reservations.stream()
                .map(Reservation::adherent)
                .toList());
    }

    // US 2

    @Test
    void document_rendu_met_la_plus_ancienne_reservation_a_disposition() {
        emprunterLeLivrePour(adulte);
        Adherent petit = new Adherent("A-0051", "M. Petit", Categorie.ADULTE);
        Adherent leroy = new Adherent("A-0062", "Mme Leroy", Categorie.ADULTE);
        service.reserver(petit, livre);
        service.reserver(leroy, livre);

        ServiceReservation serviceRenduLe19 = new ServiceReservation(
                reservationRepository, empruntRepository, horlogeAu(LocalDate.of(2026, 11, 19)));
        Optional<Reservation> miseADisposition = serviceRenduLe19.documentRendu(livre);

        assertTrue(miseADisposition.isPresent());
        assertEquals(petit, miseADisposition.orElseThrow().adherent());
        assertEquals(StatutReservation.DISPONIBLE, miseADisposition.orElseThrow().statut());
        assertEquals(LocalDate.of(2026, 11, 24), miseADisposition.orElseThrow().dateLimiteRetrait());
    }

    @Test
    void document_rendu_sans_reservation_retourne_vide() {
        Optional<Reservation> resultat = service.documentRendu(livre);

        assertTrue(resultat.isEmpty());
    }

    @Test
    void date_limite_reportee_si_elle_tombe_un_dimanche() {
        ServiceReservation serviceDimanche = new ServiceReservation(
                reservationRepository, empruntRepository, horlogeAu(LocalDate.of(2026, 11, 19)));
        emprunterLeLivrePour(adulte);
        serviceDimanche.reserver(adulte, livre);

        Reservation disponible = serviceDimanche.documentRendu(livre).orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 24), disponible.dateLimiteRetrait());
    }

    @Test
    void date_limite_non_reportee_si_elle_tombe_un_jour_d_ouverture() {
        ServiceReservation serviceMercredi = new ServiceReservation(
                reservationRepository, empruntRepository, horlogeAu(LocalDate.of(2026, 11, 18)));
        emprunterLeLivrePour(adulte);
        serviceMercredi.reserver(adulte, livre);

        Reservation disponible = serviceMercredi.documentRendu(livre).orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 21), disponible.dateLimiteRetrait());
    }

    // US 3

    @Test
    void reservation_disponible_est_valide_jusqu_a_sa_date_limite_incluse() {
        Reservation reservation = reserverPuisMettreADisposition(adulte, livre);
        reservation.mettreADisposition(LocalDate.of(2026, 11, 25));

        ServiceReservation serviceInclusif = new ServiceReservation(
                reservationRepository, empruntRepository, horlogeAu(LocalDate.of(2026, 11, 25)));

        assertTrue(serviceInclusif.expirerReservations().isEmpty());
        assertEquals(StatutReservation.DISPONIBLE, reservation.statut());
    }

    @Test
    void reservation_disponible_expire_le_lendemain_de_sa_date_limite() {
        Reservation reservation = reserverPuisMettreADisposition(adulte, livre);
        reservation.mettreADisposition(LocalDate.of(2026, 11, 24));

        ServiceReservation serviceApresEcheance = new ServiceReservation(
                reservationRepository, empruntRepository, horlogeAu(LocalDate.of(2026, 11, 25)));

        List<Reservation> expirees = serviceApresEcheance.expirerReservations();

        assertEquals(List.of(reservation), expirees);
        assertEquals(StatutReservation.EXPIREE, reservation.statut());
    }

    @Test
    void expiration_met_la_reservation_en_attente_suivante_a_disposition() {
        emprunterLeLivrePour(adulte);
        Adherent premier = new Adherent("A-0051", "M. Petit", Categorie.ADULTE);
        Adherent suivant = new Adherent("A-0062", "Mme Leroy", Categorie.ADULTE);
        service.reserver(premier, livre);
        service.reserver(suivant, livre);

        Reservation premiere = service.documentRendu(livre).orElseThrow();
        premiere.mettreADisposition(LocalDate.of(2026, 11, 24));

        ServiceReservation serviceApresEcheance = new ServiceReservation(
                reservationRepository, empruntRepository, horlogeAu(LocalDate.of(2026, 11, 25)));
        serviceApresEcheance.expirerReservations();

        Reservation suivante = reservationRepository.duDocument(livre.code()).get(1);
        assertEquals(StatutReservation.DISPONIBLE, suivante.statut());
        assertEquals(LocalDate.of(2026, 11, 28), suivante.dateLimiteRetrait());
    }

    @Test
    void expiration_ne_modifie_pas_une_reservation_toujours_valide() {
        Reservation reservation = reserverPuisMettreADisposition(adulte, livre);
        reservation.mettreADisposition(LocalDate.of(2026, 11, 28));

        assertTrue(service.expirerReservations().isEmpty());
        assertEquals(StatutReservation.DISPONIBLE, reservation.statut());
    }

    private Reservation reserverPuisMettreADisposition(Adherent adherent, Document document) {
        emprunterLeLivrePour(adherent, document);
        return service.reserver(adherent, document);
    }

    private void emprunterLeLivrePour(Adherent adherent) {
        emprunterLeLivrePour(adherent, livre);
    }

    private void emprunterLeLivrePour(Adherent adherent, Document document) {
        empruntRepository.enregistrer(new fr.tilleuls.mediatheque.model.Emprunt(
                adherent,
                document,
                MERCREDI_25_NOV,
                MERCREDI_25_NOV.plusDays(document.type().dureeEmpruntJours())));
    }

    private static Document livre(String code) {
        return new Document(code, "Livre " + code, TypeDocument.LIVRE);
    }

    private static Clock horlogeAu(LocalDate jour) {
        return Clock.fixed(jour.atStartOfDay(PARIS).toInstant(), PARIS);
    }
}
