package rikka.shizuku.server;

import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class UserServiceManagerTest {

    @Test
    public void validateTag_acceptsHyphensDotsAndUnderscores() {
        String[] accepted = {
                "stop-daemon",
                "stop.daemon",
                "stop_daemon",
                "Ghost-Mode_1.0"
        };
        for (String tag : accepted) {
            UserServiceManager.validateTag(tag);
        }
        UserServiceManager.validateTag(null);
    }

    @Test
    public void validateTag_rejectsIllegalCharacters() {
        String[] rejected = {
                "stop:daemon",
                "stop daemon",
                "stop/daemon",
                "stop;id"
        };
        for (String tag : rejected) {
            assertThrows("Expected rejection for tag: " + tag,
                    IllegalArgumentException.class,
                    () -> UserServiceManager.validateTag(tag));
        }
    }

    @Test
    public void validateProcessNameSuffix_acceptsHyphensAndRejectsIllegalCharacters() {
        String[] accepted = {
                "stop-daemon",
                "stop.daemon",
                "stop_daemon",
                "Ghost-Mode_1.0"
        };
        for (String suffix : accepted) {
            UserServiceManager.validateProcessNameSuffix(suffix);
        }
        UserServiceManager.validateProcessNameSuffix(null);

        String[] rejected = {
                "stop:daemon",
                "stop daemon",
                "stop/daemon",
                "stop;id"
        };
        for (String suffix : rejected) {
            assertThrows("Expected rejection for processNameSuffix: " + suffix,
                    IllegalArgumentException.class,
                    () -> UserServiceManager.validateProcessNameSuffix(suffix));
        }
    }

    @Test
    public void validateClassName_rejectsHyphens() {
        UserServiceManager.validateClassName("rikka.shizuku.server.MyService_1");
        assertThrows(IllegalArgumentException.class,
                () -> UserServiceManager.validateClassName("rikka.shizuku.server.My-Service"));
    }
}
