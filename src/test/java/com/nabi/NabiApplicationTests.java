package com.nabi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.nabi.service.PlanMakeService;

@SpringBootTest
class NabiApplicationTests {
	
	@Autowired
    PlanMakeService planMakeService;
	
//	@Test
	void contextLoads() {
	}
	
    

    @Test
    void getExamList() throws Exception {
        var result = planMakeService.getExamList(1L);   // DB에 있는 멤버 id
        System.out.println(result);
    }

}
