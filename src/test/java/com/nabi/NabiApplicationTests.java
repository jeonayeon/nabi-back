package com.nabi;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.nabi.repository.PlanRepository;
import com.nabi.service.plan.PlanAiFeature;
import com.nabi.service.plan.PlanMakeService;
import com.nabi.util.PythonClient;

@SpringBootTest
class NabiApplicationTests {
	
	@Autowired
    PlanMakeService planMakeService;
	
	@Autowired
	private PythonClient pythonClient;
	
	@Autowired
	private PlanRepository planRepository;
	
//	@Test
	void contextLoads() {
	}
	
    

    @Test
    void getExamList() throws Exception {
        var result = planMakeService.getExamList(2L);   // DB에 있는 멤버 id
        System.out.println(result);
    }
    
    @Test
    void getLLM() throws Exception {
    	Map<String, Object> result = pythonClient.post(PlanAiFeature.STUDY, "/ask", Map.of("message", "안녕"));
    	System.out.println(result);
    }
    
    

}
