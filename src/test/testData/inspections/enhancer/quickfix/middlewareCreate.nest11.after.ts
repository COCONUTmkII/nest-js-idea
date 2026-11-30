import { Module, NestMiddleware, NestModule, MiddlewareConsumer } from '@nestjs/common';

export class LoggerMiddleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}

@Module({})
export class AppModule  implements NestModule {

    configure(consumer: MiddlewareConsumer) {
        consumer.apply(LoggerMiddleware).forRoutes('{*splat}');
    }
}
