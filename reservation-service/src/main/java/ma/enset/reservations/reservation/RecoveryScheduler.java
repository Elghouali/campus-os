package ma.enset.reservations.reservation;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
@Configuration @EnableScheduling @Profile("demo")
class RecoveryScheduler {
    private final RequestService requests;
    RecoveryScheduler(RequestService requests){this.requests=requests;}
    @Scheduled(initialDelay=30000,fixedDelay=60000)
    void resume(){requests.recoverPending();}
}
