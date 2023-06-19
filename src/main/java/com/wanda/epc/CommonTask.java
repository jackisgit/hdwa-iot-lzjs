package com.wanda.epc;

import com.wanda.epc.device.BhLyCalculateDevice;
import com.wanda.epc.device.DsyLyCalculateDevice;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * @program:
 * @description: 冷站计算
 * @author: liuruishuo
 * @create: 2023-05-24 15:12
 **/
@Configuration
@EnableScheduling
public class CommonTask {

    @Autowired
    BhLyCalculateDevice bhlyCalculateDevice;

    @Autowired
    DsyLyCalculateDevice dsylyCalculateDevice;


    @Scheduled(cron = "0 */3 * * * ?")
    public boolean processDataBh() throws Exception {
        bhlyCalculateDevice.processData();
        return true;
    }


    @Scheduled(cron = "0 */3 * * * ?")
    public boolean processDataDsy() throws Exception {
        dsylyCalculateDevice.processData();
        return true;
    }
}
