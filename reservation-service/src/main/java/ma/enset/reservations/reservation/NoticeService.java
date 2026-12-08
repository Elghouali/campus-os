package ma.enset.reservations.reservation;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service @Profile("demo")
class NoticeService {
    private final JdbcTemplate db;
    NoticeService(JdbcTemplate db){this.db=db;}
    long unread(String username){
        return db.queryForObject("""
            select count(*) from (
                select h.occurred_at from campus_request_history h join campus_request q on q.id=h.request_id
                join campus_event e on e.id=q.event_id join campus_club c on c.id=e.club_id where c.representative=? and h.actor<>?
                union all
                select h.occurred_at from campus_event_history h join campus_event e on e.id=h.event_id
                join campus_club c on c.id=e.club_id where c.representative=? and h.actor<>?
            ) changes
            where not exists (select 1 from campus_notice_read n where n.username=? and changes.occurred_at<=n.seen_at)
            """,Long.class,username,username,username,username,username);
    }
    @Transactional
    public void markRead(String username){
        db.queryForObject("select username from users where username=? for update",String.class,username);
        if(db.update("update campus_notice_read set seen_at=CURRENT_TIMESTAMP where username=?",username)==0)
            db.update("insert into campus_notice_read(username,seen_at) values (?,CURRENT_TIMESTAMP)",username);
    }
}
