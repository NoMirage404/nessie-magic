package org.inputweave.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    private fun rule(pattern: String = "晚安", action: RuleAction = RuleAction.AFTER, value: String = "!", match: MatchKind = MatchKind.KEYWORD) = TextRule("r", "test", match = match, pattern = pattern, action = action, value = value)
    private fun engine(r: TextRule) = RuleEngine(RulePack(id = "p", name = "p", rules = listOf(r)), Random(1))
    private fun snap() = EditorSnapshot(EditorIdentity("test", 1, "field", 1), 1, "晚安", 2, 2, Composition.COMMITTED, 0)
    @Test fun keywordInsertion() { assertEquals("晚安!", engine(rule()).process(TextContext("晚安")).text) }
    @Test fun bothSides() { assertEquals("[晚安]", engine(rule(action = RuleAction.BOTH, value = "[").copy(suffix = "]")).process(TextContext("晚安")).text) }
    @Test fun replacementAndDelete() { assertEquals("早安", engine(rule(action = RuleAction.REPLACE, value = "早安")).process(TextContext("晚安")).text); assertEquals("", engine(rule(action = RuleAction.DELETE)).process(TextContext("晚安")).text) }
    @Test fun commandsRespectBoundaries() { val e = engine(rule("/gg", RuleAction.EXPAND, "谢谢", MatchKind.COMMAND)); assertEquals("谢谢 ", e.process(TextContext("/gg ")).text); assertEquals("x/gg", e.process(TextContext("x/gg")).text); assertEquals("/ggx", e.process(TextContext("/ggx")).text) }
    @Test fun wholeWord() { val e = engine(rule("cat", match = MatchKind.WHOLE_WORD)); assertEquals("cat! cats", e.process(TextContext("cat cats")).text) }
    @Test fun prefixSuffix() { assertEquals("x! xx", engine(rule("x", match = MatchKind.PREFIX)).process(TextContext("x xx")).text); assertEquals("xx x!", engine(rule("x", match = MatchKind.SUFFIX)).process(TextContext("xx x")).text) }
    @Test fun regexRunsOffline() { assertEquals("电话 #", engine(rule("[0-9]+", RuleAction.REPLACE, "#", MatchKind.REGEX)).process(TextContext("电话 12345")).text) }
    @Test(expected = com.google.re2j.PatternSyntaxException::class) fun unsafeRegexFeaturesRejected() { engine(rule("(a)\\1", match = MatchKind.REGEX)) }
    @Test fun zeroLengthRegexDoesNotLoop() { assertEquals("abc", engine(rule("^", match = MatchKind.REGEX)).process(TextContext("abc")).text) }
    @Test fun randomChoices() { val result = engine(rule(action = RuleAction.RANDOM_EMOTICON).copy(choices = listOf("☺"))).process(TextContext("晚安")); assertEquals("晚安☺", result.text) }
    @Test fun executionLimit() { assertEquals("晚安!晚安", engine(rule()).process(TextContext("晚安晚安")).text) }
    @Test fun suppressionAndRepeat() { assertEquals("晚安", engine(rule()).process(TextContext("晚安"), setOf("p/r")).text); assertEquals("晚安!", engine(rule().copy(allowRepeat = true)).process(TextContext("晚安"), setOf("p/r")).text) }
    @Test fun selectionScope() { assertEquals("晚安 晚安!", engine(rule().copy(scope = TextScope.SELECTION)).process(TextContext("晚安 晚安", 3, 5)).text) }
    @Test fun priorityFirstMatch() { val p = RulePack(id = "p", name = "p", rules = listOf(rule().copy(id = "low"), rule(value = "?").copy(id = "high", priority = 5)), conflict = ConflictPolicy.FIRST_MATCH); assertEquals("晚安?", RuleEngine(p).process(TextContext("晚安")).text) }
    @Test fun caseAndWidth() { assertEquals("ABC", engine(rule(action = RuleAction.UPPERCASE, match = MatchKind.ALWAYS)).process(TextContext("abc")).text); assertEquals("Ａ　１", engine(rule(action = RuleAction.FULL_WIDTH, match = MatchKind.ALWAYS)).process(TextContext("A 1")).text); assertEquals("A 1", engine(rule(action = RuleAction.HALF_WIDTH, match = MatchKind.ALWAYS)).process(TextContext("Ａ　１")).text) }
    @Test fun dictionaryLongestPhrase() { assertEquals("软件和发", engine(rule(action = RuleAction.DICTIONARY, match = MatchKind.ALWAYS).copy(dictionary = mapOf("軟體" to "软件", "體" to "体", "發" to "发"))).process(TextContext("軟體和發")).text) }
    @Test fun dynamicDate() { assertTrue(engine(rule("/date", RuleAction.DATETIME, "{{date}}" )).process(TextContext("/date")).text.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) }
    @Test fun staleTextAndEditorRejected() { val s = snap(); assertTrue(WriteGuard.canApply(s, s)); assertFalse(WriteGuard.canApply(s, s.copy(text = "晚安啊"))); assertFalse(WriteGuard.canApply(s, s.copy(identity = s.identity.copy(generation = 2)))); assertFalse(WriteGuard.canApply(s, s.copy(identity = s.identity.copy(packageName = "other")))); assertFalse(WriteGuard.canApply(s, s.copy(revision = 2))); assertFalse(WriteGuard.canApply(s, s.copy(selectionStart = 0))) }
    @Test fun compositionAlwaysBlocked() { val s = snap(); assertFalse(WriteGuard.canApply(s, s.copy(composition = Composition.COMPOSING), true)); assertFalse(WriteGuard.canApply(s, s.copy(composition = Composition.UNKNOWN))); assertTrue(WriteGuard.canApply(s, s.copy(composition = Composition.UNKNOWN), true)) }
    @Test fun diffKeepsSurrogatePairs() { val p = WriteGuard.diff("a😀b", "a😃b"); assertEquals(TextPatch(1, 3, "😃"), p); assertEquals("a😃b", "a😀b".replaceRange(p.start,p.end,p.replacement)) }
    @Test fun diffRoundTrip() { for ((a,b) in listOf("" to "你", "你好" to "", "ABC" to "AxBC", "😀x" to "😃x", "abc" to "abc", "a😀" to "a")) { val p = WriteGuard.diff(a,b); assertEquals(b,a.replaceRange(p.start,p.end,p.replacement)) } }
    @Test fun cursorMapping() { assertEquals(4, WriteGuard.cursorAfter(2, TextPatch(0,2,"四个汉字"))) }
    @Test fun repeatGuardClearsAfterDeletionOrSwitch() { val g=RepeatGuard();g.observe(snap());g.record(setOf("r"));assertEquals(setOf("r"),g.blocked());g.observe(snap().copy(text="晚"));assertTrue(g.blocked().isEmpty());g.record(setOf("r"));g.observe(snap().copy(identity=snap().identity.copy(generation=2)));assertTrue(g.blocked().isEmpty()) }
    @Test fun triggerCombinationAndAppScope() { val c=TriggerConfig(id="t",name="t",enabled=true,conditions=listOf(TriggerCondition(TriggerKind.KEYWORD,"晚安"),TriggerCondition(TriggerKind.IDLE)),combination=Combination.ALL,allowPackages=setOf("test"));val e=TriggerEngine();assertTrue(e.matches(c,TriggerEvent(snap(),idleMs=1000)));assertFalse(e.matches(c,TriggerEvent(snap(),idleMs=10)));assertFalse(e.matches(c.copy(denyPackages=setOf("test")),TriggerEvent(snap(),idleMs=1000)));assertFalse(e.matches(c,TriggerEvent(snap().copy(composition=Composition.UNKNOWN),idleMs=1000))) }
    @Test fun resourceRoundTrip() { val r=Resource.Style(StyleCard(id="test",name="test",systemPrompt="改写"));assertEquals(r,ResourceCodec.decode(ResourceCodec.encode(r))) }
    @Test(expected=IllegalArgumentException::class) fun resourceRejectsWrongSchema() { ResourceCodec.decode("""{"schemaVersion":2,"kind":"style","id":"a","name":"a","systemPrompt":"x"}""") }
    @Test(expected=Exception::class) fun resourceCannotChangeEndpoint() { ResourceCodec.decode("""{"schemaVersion":1,"kind":"style","id":"a","name":"a","systemPrompt":"x","baseUrl":"https://evil.invalid"}""") }
    @Test(expected=Exception::class) fun resourceCannotCarryKeys() { ResourceCodec.decode("""{"schemaVersion":1,"kind":"style","id":"a","name":"a","systemPrompt":"x","apiKey":"secret"}""") }
    @Test(expected=IllegalArgumentException::class) fun missingDependenciesRejected() { ResourceCodec.validateDependencies(listOf(Resource.Style(StyleCard(id="s",name="s",systemPrompt="s",dependencies=listOf("missing"))))) }
    @Test(expected=IllegalArgumentException::class) fun cyclicDependenciesRejected() { ResourceCodec.validateDependencies(listOf(Resource.Style(StyleCard(id="s",name="s",systemPrompt="s",dependencies=listOf("x"))),Resource.Style(StyleCard(id="x",name="x",systemPrompt="x",dependencies=listOf("s"))))) }
    @Test fun workflowOrder()=runTest { val pack=RulePack(id="p",name="p",rules=listOf(rule("古文",value="☺")));val style=StyleCard(id="s",name="s",systemPrompt="s");val resolver=object:ResourceResolver{override fun style(id:String)=style;override fun rules(id:String)=pack;override fun workflow(id:String):Workflow?=null};val flow=Workflow(id="f",name="f",steps=listOf(WorkflowStep(StepType.AI,"s"),WorkflowStep(StepType.RULE,"p")));assertEquals("古文☺",WorkflowEngine(resolver){_,_->"古文"}.execute(flow,TextContext("现代文")).text) }
}
