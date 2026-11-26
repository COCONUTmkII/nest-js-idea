import { MiddlewareConsumer, Module, NestMiddleware, NestModule } from '@nestjs/common';

export class Logger<caret>Middleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}

@Module({})
export class AppModule implements NestModule {
    configure(consumer: MiddlewareConsumer) {
        consumer.apply(OtherMiddleware).forRoutes('{*splat}');
    }
}

class OtherMiddleware implements NestMiddleware {
    use(req: any, res: any, next: () => void) {
        next();
    }
}
