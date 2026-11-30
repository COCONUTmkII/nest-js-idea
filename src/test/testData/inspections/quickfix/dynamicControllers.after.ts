import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({imports: [NewTestModule], controllers: [TestController]})
export class SessionModule {
    static forRoot(): DynamicModule {
        return {
            module: SessionModule,
            controllers: [],
        };
    }
}

@Controller()
export class TestController {}
