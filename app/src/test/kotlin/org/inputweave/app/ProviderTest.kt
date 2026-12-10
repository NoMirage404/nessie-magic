package org.inputweave.app

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.inputweave.app.ai.OpenAiCompatible
import org.inputweave.core.*
import org.junit.Assert.*
import org.junit.Test

class ProviderTest {
    @Test fun realHttpProtocolRequestAndModelList() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"转换结果"}}]}"""))
            server.enqueue(MockResponse().setBody("""{"data":[{"id":"user-model"}]}"""))
            val profile=ModelProfile("p","test",baseUrl=server.url("/custom/v1").toString(),model="editable-model",allowCleartextLocal=true)
            val adapter=OpenAiCompatible()
            assertEquals("转换结果",adapter.complete(profile,"not-a-real-key",StyleCard(id="s",name="s",systemPrompt="改写"),"输入"))
            val req=server.takeRequest();assertEquals("/custom/v1/chat/completions",req.path);assertEquals("Bearer not-a-real-key",req.getHeader("Authorization"));assertTrue(req.body.readUtf8().contains("editable-model"))
            assertEquals(listOf("user-model"),adapter.models(profile,null));assertEquals("/custom/v1/models",server.takeRequest().path)
        }
    }
    @Test(expected=IllegalArgumentException::class) fun cleartextRemoteBlocked()=runBlocking { OpenAiCompatible().models(ModelProfile("p","p",baseUrl="http://example.invalid/v1",model="m",allowCleartextLocal=true),null);Unit }
    @Test(expected=IllegalArgumentException::class) fun credentialsInUrlBlocked()=runBlocking { OpenAiCompatible().models(ModelProfile("p","p",baseUrl="https://user:secret@example.invalid/v1",model="m"),null);Unit }
}
