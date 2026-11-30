import { Controller, DynamicModule, Module } from '@nestjs/common';

@Module({
    imports: [],
    controllers: [TestController]
})
export class SessionModule {
    static forRoot(): DynamicModule {
        return {
            module: SessionModule,
            providers: [SessionService],
        };
    }
}

@Controller()
export class TestController {}
