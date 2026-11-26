import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({})
export class SessionModule {
    static forRoot(): DynamicModule {
        const result = {
            module: SessionModule,
            controllers: [TestController],
        };
        return result;
    }
}

@Controller()
export class TestController {}
