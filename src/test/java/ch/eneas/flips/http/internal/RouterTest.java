package ch.eneas.flips.http.internal;

import ch.eneas.flips.http.HttpHandler;
import ch.eneas.flips.http.HttpResponse;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RouterTest {
    private static final HttpHandler HANDLER = r -> HttpResponse.ok();
    private static final HttpHandler OTHER = r -> HttpResponse.notFound();

    private final Router router = new Router();
    private final Object owner = new Object();

    @Test
    void match_whenParameterSegment_thenDecodesValue() {
        // arrange
        router.register(owner, "GET", "/users/{name}", HANDLER);
        // act
        Router.Result result = router.match("GET", "/users/J%C3%BCrg+x");
        // assert
        assertThat(result).isEqualTo(new Router.Found(HANDLER, Map.of("name", "Jürg+x")));
    }

    @Test
    void match_whenLiteralAndParameterMatch_thenLiteralWins() {
        // arrange
        router.register(owner, "GET", "/users/{name}", HANDLER);
        router.register(owner, "GET", "/users/me", OTHER);
        // act
        Router.Result result = router.match("GET", "/users/me");
        // assert
        assertThat(result).isEqualTo(new Router.Found(OTHER, Map.of()));
    }

    @Test
    void match_whenWildcard_thenCapturesRest() {
        // arrange
        router.register(owner, "GET", "/files/*", HANDLER);
        // act
        Router.Result result = router.match("GET", "/files/a/b.txt");
        // assert
        assertThat(result).isEqualTo(new Router.Found(HANDLER, Map.of("*", "a/b.txt")));
    }

    @Test
    void match_whenHeadAndOnlyGetRoute_thenUsesGetRoute() {
        // arrange
        router.register(owner, "GET", "/", HANDLER);
        // act
        Router.Result result = router.match("HEAD", "/");
        // assert
        assertThat(result).isEqualTo(new Router.Found(HANDLER, Map.of()));
    }

    @Test
    void match_whenOtherMethod_thenMethodNotAllowed() {
        // arrange
        router.register(owner, "GET", "/a", HANDLER);
        router.register(owner, "POST", "/a", HANDLER);
        // act
        Router.Result result = router.match("DELETE", "/a");
        // assert
        assertThat(result).isEqualTo(new Router.MethodNotAllowed(Set.of("GET", "HEAD", "POST")));
    }

    @Test
    void match_whenUnknownPathOrTrailingSlash_thenNotFound() {
        // arrange
        router.register(owner, "GET", "/a", HANDLER);
        // act
        Router.Result unknown = router.match("GET", "/b");
        Router.Result trailing = router.match("GET", "/a/");
        // assert
        assertThat(unknown).isInstanceOf(Router.NotFound.class);
        assertThat(trailing).isInstanceOf(Router.NotFound.class);
    }

    @Test
    void match_whenInvalidEncoding_thenThrows() {
        // arrange
        router.register(owner, "GET", "/a/{x}", HANDLER);
        // act, assert
        assertThatThrownBy(() -> router.match("GET", "/a/%zz")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> router.match("GET", "/a/%00")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unregisterAll_whenOwner_thenOnlyRemovesItsRoutes() {
        // arrange
        Object other = new Object();
        router.register(owner, "GET", "/a", HANDLER);
        router.register(other, "GET", "/b", HANDLER);
        // act
        router.unregisterAll(owner);
        // assert
        assertThat(router.match("GET", "/a")).isInstanceOf(Router.NotFound.class);
        assertThat(router.match("GET", "/b")).isInstanceOf(Router.Found.class);
    }

    @Test
    void register_whenInvalidOrDuplicate_thenThrows() {
        // arrange
        router.register(owner, "GET", "/a", HANDLER);
        // act, assert
        assertThatThrownBy(() -> router.register(owner, "GET", "/a", HANDLER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> router.register(owner, "GET", "a", HANDLER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> router.register(owner, "GET", "/a//b", HANDLER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> router.register(owner, "GET", "/*/b", HANDLER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> router.register(owner, "GET", "/{x}/{x}", HANDLER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> router.register(owner, "get", "/b", HANDLER)).isInstanceOf(IllegalArgumentException.class);
    }
}
