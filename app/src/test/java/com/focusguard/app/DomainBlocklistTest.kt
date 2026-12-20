package com.focusguard.app

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class DomainBlocklistTest {
    private val rules = setOf("*shorts*","*.desi","foo.bar*","example.org")
    private fun blocked(value: String) = DomainBlocklist.matchesBlocklist(value,emptySet(),rules)
    @Test fun substrings() = assertTrue(blocked("m.youtube.shorts.example.com"))
    @Test fun wildcardTld() = assertTrue(blocked("videos.desi"))
    @Test fun dotLiteral() = assertFalse(blocked("fooxbar.net"))
    @Test fun prefix() = assertTrue(blocked("foo.bar.net"))
    @Test fun parent() = assertTrue(blocked("news.example.org"))
    @Test fun lookalike() = assertFalse(blocked("notexample.org"))
    @Test fun benignTld() = assertFalse(blocked("essex.org"))
    @Test fun normalization() = assertEquals("example.org",DomainBlocklist.normalize(" HTTPS://WWW.Example.org:443/a?private=1"))
    @Test fun invalidHost() = assertFalse(DomainBlocklist.validRule("**"))
    @Test fun adultIndependent() = assertFalse(DomainBlocklist.matchesBlocklist("test.xxx",emptySet(),rules,adult=false))
    @Test fun adultTld() = assertTrue(blocked("test.xxx"))
    @Test fun explicitSet() = assertTrue(DomainBlocklist.matchesBlocklist("a.example.net",setOf("example.net"),emptySet()))
}
