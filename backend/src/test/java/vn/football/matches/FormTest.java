package vn.football.matches;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import vn.football.matches.ScheduleRepository.*;
import vn.football.matches.FormService.Game;

class FormTest {
    private Game game(int id, boolean home, int h, int a, Score pens) {
        var team = new Ref("1","A");
        var rival = new Ref("2","B");
        return new Game(new Match(""+id,null,"1","1",null,home?team:rival,home?rival:team,
            Instant.EPOCH,null,h<0?"POSTPONED":"FINISHED",null,h<0?null:new Score(h,a),pens),null);
    }

    @Test void newestFive() {
        var games = List.of(game(1,true,0,3,null),game(5,true,1,1,null),game(4,true,0,2,null),
            game(7,true,-1,0,null),game(6,true,1,1,new Score(4,3)),game(3,false,0,1,null),game(2,true,2,0,null));
        var form = FormService.calculate("1",games);
        assertEquals(List.of("W","D","L","W","W"),form.matches().stream().map(m->m.outcome()).toList());
        assertEquals(5,form.played());
        assertEquals(3,form.won());
        assertEquals(1,form.drawn());
        assertEquals(1,form.lost());
    }

    @Test void cannotInferMissingResult() {
        var game=game(1,true,1,1,new Score(3,3));
        assertThrows(IllegalStateException.class,()->FormService.calculate("1",List.of(game)));
    }

    @Test void shortSample() {
        var loss = game(9,false,1,1,new Score(5,4));
        var win = new Game(game(1,true,1,0,null).match(),Instant.EPOCH.plusSeconds(1));
        var form = FormService.calculate("1",List.of(loss,win));
        assertEquals(3,FormService.calculate("1",List.of(loss,win,game(3,true,0,0,null))).played());
        assertEquals(2,form.played());
        assertEquals("W",form.matches().getFirst().outcome());
        assertEquals(1,form.lost());
        assertEquals(0,FormService.calculate("1",List.of()).played());
    }
}
